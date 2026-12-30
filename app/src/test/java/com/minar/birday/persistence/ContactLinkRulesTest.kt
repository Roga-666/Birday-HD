package com.minar.birday.persistence

import com.minar.birday.model.Event
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ContactLinkRulesTest {
    private val stored = Event(21, name = "Example", surname = "Person",
        originalDate = LocalDate.of(1991, 12, 30), favorite = true,
        notes = "Keep this note", image = byteArrayOf(1), contactSource = "contact-a#1",
        contactLookupUri = "content://com.android.contacts/contacts/lookup/a/1",
        contactEventId = 1, contactLinked = true)
    private val fresh = stored.copy(id = 0, name = "Updated", favorite = false,
        notes = "", originalDate = LocalDate.of(1993, 12, 30), image = byteArrayOf(2))

    @Test fun birthYearPhotoAndNameRefreshWithoutReplacingEvent() {
        val result = mergeLinkedEvent(stored, fresh)
        assertEquals(21, result.id)
        assertEquals(LocalDate.of(1993, 12, 30), result.originalDate)
        assertEquals("Updated", result.name)
        assertEquals(true, result.favorite)
        assertEquals("Keep this note", result.notes)
        assertArrayEquals(byteArrayOf(2), result.image)
    }

    @Test fun explicitPhotoOverrideIsPreserved() {
        val result = mergeLinkedEvent(stored.copy(photoOverride = true), fresh)
        assertArrayEquals(byteArrayOf(1), result.image)
        assertTrue(result.photoOverride)
    }

    @Test fun removingContactPhotoAndBirthYearUpdatesTheRecord() {
        val result = mergeLinkedEvent(stored, fresh.copy(image = null, yearMatter = false))
        assertNull(result.image)
        assertEquals(false, result.yearMatter)
    }

    @Test fun legacyRepairAllowsYearChangeButNotOtherDayOrPerson() {
        assertTrue(matchesLegacyBirthday(stored, fresh.copy(name = stored.name)))
        assertFalse(matchesLegacyBirthday(stored, fresh))
        assertFalse(matchesLegacyBirthday(stored,
            fresh.copy(name = stored.name, originalDate = LocalDate.of(1993, 12, 31))))
    }
}
