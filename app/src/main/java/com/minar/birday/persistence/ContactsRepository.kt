package com.minar.birday.persistence

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.provider.ContactsContract
import androidx.annotation.RequiresPermission
import androidx.core.database.getStringOrNull
import androidx.preference.PreferenceManager
import com.minar.birday.model.ContactInfo
import com.minar.birday.model.Event
import com.minar.birday.model.EventCode
import com.minar.birday.model.ImportedEvent
import java.time.LocalDate


// Fetches the contacts from the system. It needs all contacts related permissions in order to work properly
class ContactsRepository {

    companion object {
        // Titles, middle names and suffixes are part of the name unless the user opts out
        private const val PREF_FULL_NAME = "contacts_full_name"

        fun useFullName(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(PREF_FULL_NAME, true)
    }

    @RequiresPermission(Manifest.permission.READ_CONTACTS)
    private fun getContactEvents(resolver: ContentResolver, fullName: Boolean): List<ImportedEvent> {
        val contacts = queryContacts(resolver, fullName, includeImages = false).associateBy { it.id }
        val events = mutableListOf<ImportedEvent>()
        val lookupAndImage = mutableMapOf<String, Pair<String?, ByteArray?>>()
        val cursor = requireNotNull(resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.CommonDataKinds.Event.DATA,
                ContactsContract.CommonDataKinds.Event.TYPE, ContactsContract.CommonDataKinds.Event.LABEL,
                ContactsContract.Data._ID),
            ContactsContract.Data.MIMETYPE + " = ?",
            arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE), null
        )) { "Contact events provider unavailable" }
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getString(0)
                val contact = contacts[id] ?: continue
                val date = it.getString(1) ?: continue
                val type = when (it.getInt(2)) {
                    ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY -> EventCode.ANNIVERSARY
                    ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY -> EventCode.BIRTHDAY
                    else -> EventCode.OTHER
                }
                val (lookup, photo) = lookupAndImage.getOrPut(id) {
                    val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id.toLong())
                    val link = ContactsContract.Contacts.getLookupUri(resolver, uri)
                    link?.toString() to link?.let { u -> contactThumbnail(resolver, u) }
                }
                events.add(ImportedEvent(id, contact.fullName, date, photo, type.name,
                    if (it.getInt(2) == ContactsContract.CommonDataKinds.Event.TYPE_CUSTOM) it.getString(3) else null,
                    lookup, it.getLong(4)))
            }
        }
        return events
    }

    @RequiresPermission(Manifest.permission.READ_CONTACTS)
    fun queryContacts(resolver: ContentResolver, fullName: Boolean = true, includeImages: Boolean = true): List<ContactInfo> {
        val contactsInfo = mutableListOf<ContactInfo>()
        val idsSet = mutableSetOf<String>() // For faster lookup, keep them in sync

        // Retrieve each part of the name and the ID
        val cursor = resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.StructuredName.CONTACT_ID,
                ContactsContract.CommonDataKinds.StructuredName.PREFIX,
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,
                ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                ContactsContract.CommonDataKinds.StructuredName.SUFFIX
            ),
            ContactsContract.Data.MIMETYPE + " = ?",
            arrayOf(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
            ContactsContract.Data.IS_SUPER_PRIMARY + " DESC, " + ContactsContract.Data.IS_PRIMARY + " DESC"
        )

        requireNotNull(cursor) { "Contacts provider unavailable" }
        cursor.use {
        if (cursor.count > 0) {
            // For each contact, get the image and the data
            while (cursor.moveToNext()) {
                val idValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.CONTACT_ID)
                val prefixValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.PREFIX)
                val firstNameValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
                val middleNameValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME)
                val lastNameValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
                val suffixValue =
                    cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.SUFFIX)
                // Control the values, the contact must have at least a name to be imported
                if (idValue < 0 || firstNameValue < 0) continue

                // Given the column indexes, retrieve the values. Don't process duplicate ids
                val id = cursor.getString(idValue)
                if (idsSet.contains(id)) continue

                val unknownString = "??"
                val prefix = cursor.getStringOrNull(prefixValue) ?: ""
                val firstName = cursor.getString(firstNameValue) ?: unknownString
                val middleName = cursor.getStringOrNull(middleNameValue) ?: ""
                val lastName = cursor.getStringOrNull(lastNameValue) ?: ""
                val suffix = cursor.getStringOrNull(suffixValue) ?: ""

                // The format at this time is first name, last name (+ extra stuff, if wanted)
                val birdayFirstName =
                    (if (fullName) "$prefix $firstName $middleName" else firstName)
                        .replace(',', ' ').trim()
                val birdayLastName =
                    (if (fullName) "$lastName $suffix" else lastName)
                        .replace(',', ' ').trim()

                val image = if (includeImages) contactThumbnail(resolver, ContentUris.withAppendedId(
                    ContactsContract.Contacts.CONTENT_URI, id.toLong()
                )) else null

                val contactInfo = ContactInfo(
                    id = id,
                    name = birdayFirstName,
                    surname = birdayLastName,
                    image = image,
                )
                contactsInfo.add(contactInfo)
                idsSet.add(id) // For faster lookup


            }
        }

        }
        return contactsInfo
    }

    @RequiresPermission(Manifest.permission.READ_CONTACTS)
    fun getEventsFromContacts(resolver: ContentResolver, fullName: Boolean = true): List<Event> {
        return getContactEvents(resolver, fullName).mapNotNull { contact ->
            // Take the name and split it to separate name and surname
            val splitName = contact.completeName.split(",")
            var countYear = true
            val notes = contact.customLabel

            val name: String = splitName[0].trim()
            val surname = if (splitName.size == 2) splitName[1].trim() else ""

            try {
                // Missing year, simply don't consider the year exactly like the contacts app does
                var parseDate = contact.eventDate
                if (parseDate.length < 8) {
                    parseDate = "2000-" + contact.eventDate.trimStart('-')
                    countYear = false
                }

                Event(
                    id = 0,
                    name = name,
                    surname = surname,
                    originalDate = LocalDate.parse(parseDate),
                    yearMatter = countYear,
                    type = contact.eventType,
                    image = contact.image,
                    notes = notes,
                    contactSource = if (contact.lookupUri != null && contact.rowId != null)
                        "${contact.lookupUri}#${contact.rowId}" else "",
                    contactLookupUri = contact.lookupUri,
                    contactEventId = contact.rowId,
                    contactLinked = contact.lookupUri != null && contact.rowId != null,
                )
            } catch (_: Exception) {
                null
            }
        }
        .distinctBy { listOf(it.contactLookupUri, it.type, it.originalDate, it.yearMatter) }
    }

    @RequiresPermission(Manifest.permission.READ_CONTACTS)
    fun findContactIdByName(resolver: ContentResolver, givenName: String, familyName: String): String? {
        val selection = ContactsContract.Data.MIMETYPE + " = ? AND " +
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME + " = ? AND " +
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME + " = ?"
        val selectionArgs = arrayOf(
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
            givenName,
            familyName
        )
        val cursor = resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.StructuredName.CONTACT_ID),
            selection,
            selectionArgs,
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val idIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.CONTACT_ID)
                if (idIndex >= 0) {
                    val ids = mutableSetOf(it.getString(idIndex))
                    while (it.moveToNext()) ids.add(it.getString(idIndex))
                    return ids.singleOrNull()
                }
            }
        }
        return null
    }

}