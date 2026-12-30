package com.minar.birday.persistence

import com.minar.birday.model.Event
import java.time.MonthDay

/** Update a contact-backed event without changing its local identity or user preferences. */
internal fun mergeLinkedEvent(old: Event, fresh: Event): Event = old.copy(
    name = fresh.name,
    surname = fresh.surname,
    type = fresh.type,
    originalDate = fresh.originalDate,
    yearMatter = fresh.yearMatter,
    image = if (old.photoOverride) old.image else fresh.image,
    contactSource = fresh.contactSource,
    contactLookupUri = fresh.contactLookupUri,
    contactEventId = fresh.contactEventId,
    contactLinked = true,
    nextDateOverride = if (old.originalDate != fresh.originalDate) null else old.nextDateOverride,
)

/** Legacy repair candidates must share a name, event kind and month/day, never name alone. */
internal fun matchesLegacyBirthday(a: Event, b: Event) =
    a.name.equals(b.name, true) && a.surname.orEmpty().equals(b.surname.orEmpty(), true) &&
        a.type == b.type && MonthDay.from(a.originalDate) == MonthDay.from(b.originalDate)
