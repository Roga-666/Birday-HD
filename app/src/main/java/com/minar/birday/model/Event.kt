package com.minar.birday.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.annotations.Expose
import java.time.LocalDate

@Entity(
    indices = [Index(
        value = arrayOf("name", "surname", "originalDate", "contactSource"),
        unique = true
    )]
)
data class Event(
    @PrimaryKey(autoGenerate = true)
    val id: Int,
    @Expose
    val type: String? = EventCode.BIRTHDAY.name,
    @Expose
    val name: String,
    @Expose
    val surname: String? = "",
    val favorite: Boolean? = false,
    @Expose
    val yearMatter: Boolean? = true,
    @Expose
    val originalDate: LocalDate,
    @Expose
    val notes: String? = "",
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val image: ByteArray? = null,
    // Null for the Gregorian calendar, else the key of an EventCalendar
    @Expose
    val calendar: String? = null,
    // Computed from the calendar and stored, since SQL can't: see refreshCalendarDates()
    val nextDateOverride: LocalDate? = null,
    // Empty source denotes a manually created or legacy unlinked event.
    @ColumnInfo(defaultValue = "''")
    val contactSource: String = "",
    val contactLookupUri: String? = null,
    val contactEventId: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val contactLinked: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val photoOverride: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Event

        if (id != other.id) return false
        if (type != other.type) return false
        if (name != other.name) return false
        if (surname != other.surname) return false
        if (originalDate != other.originalDate) return false
        if (!image.contentEquals(other.image)) return false
        if (calendar != other.calendar) return false
        if (contactSource != other.contactSource || contactLookupUri != other.contactLookupUri ||
            contactEventId != other.contactEventId || contactLinked != other.contactLinked ||
            photoOverride != other.photoOverride) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + (type?.hashCode() ?: 0)
        result = 31 * result + name.hashCode()
        result = 31 * result + (surname?.hashCode() ?: 0)
        result = 31 * result + (favorite?.hashCode() ?: 0)
        result = 31 * result + (yearMatter?.hashCode() ?: 0)
        result = 31 * result + originalDate.hashCode()
        result = 31 * result + (notes?.hashCode() ?: 0)
        result = 31 * result + (image?.contentHashCode() ?: 0)
        result = 31 * result + (calendar?.hashCode() ?: 0)
        result = 31 * result + contactSource.hashCode()
        result = 31 * result + (contactLookupUri?.hashCode() ?: 0)
        result = 31 * result + (contactEventId?.hashCode() ?: 0)
        result = 31 * result + contactLinked.hashCode()
        result = 31 * result + photoOverride.hashCode()
        return result
    }
}