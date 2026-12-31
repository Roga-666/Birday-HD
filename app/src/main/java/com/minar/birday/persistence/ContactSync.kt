package com.minar.birday.persistence

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.minar.birday.model.Event
import com.minar.birday.model.EventCode

/**
 * The Contacts provider is authoritative for linked dates, names and photos.
 * Only unambiguous identity matches are updated. User notes, favorites and photo overrides survive.
 * Unlinked legacy events are never changed without explicit opt-in.
 */
object ContactSync {
    data class Report(val added: Int = 0, val updated: Int = 0, val unlinked: Int = 0)

    fun hasPermission(context: Context) = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun synchronize(context: Context, addNew: Boolean? = null, adoptLegacy: Boolean = false): Report {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED) return Report()
        return try {
            val snapshot = ContactsRepository().getEventsFromContacts(
                context.contentResolver, ContactsRepository.useFullName(context)
            ).filter { it.contactSource.isNotEmpty() }
            if (!hasPermission(context)) return Report()
            val autoAdd = addNew ?: PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("auto_import", true)
            reconcile(context, snapshot, fullSnapshot = true, addNew = autoAdd, adoptLegacy = adoptLegacy)
        } catch (_: SecurityException) {
            // Permission can be revoked during the read or lookup; retain the cached events.
            // An exception during reconciliation rolls back its database transaction.
            Report()
        }
    }

    @Synchronized
    fun importSelected(context: Context, events: List<Event>) {
        if (!hasPermission(context)) return
        try {
            reconcile(context, events.filter { it.contactSource.isNotEmpty() }, false, true, false)
        } catch (_: SecurityException) {
            // Leave cached events untouched when Contacts access is revoked.
        }
    }

    private fun reconcile(
        context: Context, snapshot: List<Event>, fullSnapshot: Boolean, addNew: Boolean,
        adoptLegacy: Boolean,
    ): Report {
        val db = EventDatabase.getBirdayDatabase(context)
        val dao = db.eventDao()
        var added = 0
        var updated = 0
        var unlinked = 0
        val resolver = context.contentResolver
        val canonical = mutableMapOf<String, String?>()
        fun resolve(value: String?): String? = value?.let {
            if (canonical.containsKey(it)) canonical[it]
            else ContactsContract.Contacts.lookupContact(resolver, Uri.parse(it))
                ?.toString().also { found -> canonical[it] = found }
        }
        db.runInTransaction {
            val local = dao.getEventsStatic()
            val sources = snapshot.groupBy { resolve(it.contactLookupUri) }
            val existing = local.filter { it.contactSource.isNotEmpty() }
            val used = mutableSetOf<String>()
            val matched = mutableSetOf<Int>()
            fun update(old: Event, fresh: Event) {
                val replacement = mergeLinkedEvent(old, fresh)
                if (replacement != old || replacement.yearMatter != old.yearMatter) {
                    dao.updateSyncedEvent(replacement)
                    updated++
                }
                used.add(fresh.contactSource)
                matched.add(old.id)
            }
            // Exact event-row identity first; never use a name to resolve two people.
            existing.forEach { old ->
                val current = resolve(old.contactLookupUri) ?: return@forEach
                val fresh = sources[current].orEmpty().singleOrNull {
                    it.contactEventId == old.contactEventId && it.contactSource !in used
                }
                if (fresh != null) update(old, fresh)
            }
            // Providers can recreate data rows. Only relink when BOTH sides have exactly one
            // event of this type for the same persistent contact.
            existing.filter { it.id !in matched }.forEach { old ->
                val current = resolve(old.contactLookupUri)
                val candidates = sources[current].orEmpty().filter { it.type == old.type }
                val existingSame = existing.count {
                    current != null && resolve(it.contactLookupUri) == current && it.type == old.type
                }
                val fresh = candidates.singleOrNull()
                if (current != null && existingSame == 1 && fresh != null && fresh.contactSource !in used) {
                    update(old, fresh)
                } else if (fullSnapshot && old.contactLinked) {
                    dao.updateSyncedEvent(old.copy(contactLinked = false))
                    unlinked++
                }
            }
            // An older Birday backup has no provenance. Do not guess based on names alone.
            // Explicit legacy linking requires a unique name + type + month/day on BOTH sides.
            val legacy = local.filter { it.contactSource.isEmpty() }
            snapshot.filter { it.contactSource !in used }.forEach { fresh ->
                val candidates = legacy.filter { matchesLegacyBirthday(it, fresh) }
                if (candidates.isNotEmpty()) {
                    if (adoptLegacy && candidates.size == 1 &&
                        snapshot.count { matchesLegacyBirthday(candidates.first(), it) } == 1 &&
                        candidates.first().id !in matched) {
                        update(candidates.first(), fresh)
                    }
                    // Don't silently duplicate or overwrite an unlinked/manual birthday.
                    return@forEach
                }
                if (!addNew) return@forEach
                // A merged contact with conflicting birthday rows is ambiguous; avoid importing
                // two birthdays for the same person. The user can resolve the source in Contacts.
                if (fresh.type == EventCode.BIRTHDAY.name &&
                    snapshot.count { it.contactLookupUri == fresh.contactLookupUri && it.type == fresh.type } > 1)
                    return@forEach
                if (dao.insertSyncedEvent(fresh) != -1L) added++
            }
        }
        return Report(added, updated, unlinked)
    }
}
