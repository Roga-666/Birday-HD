package com.minar.birday.persistence

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.provider.ContactsContract
import java.io.ByteArrayOutputStream

/** Read the current primary aggregate-contact photo, never a stale raw-contact thumbnail first. */
fun readContactPhoto(resolver: ContentResolver, uri: Uri, maxSize: Int = 1024): Bitmap? {
    if (uri.authority != ContactsContract.AUTHORITY) return null
    fun open() = ContactsContract.Contacts.openContactPhotoInputStream(resolver, uri, true)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = open() ?: return null
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize * 2) sample *= 2
    val decoded = open()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val size = minOf(decoded.width, decoded.height, maxSize)
    return ThumbnailUtils.extractThumbnail(decoded, size, size, ThumbnailUtils.OPTIONS_RECYCLE_INPUT)
}

/** Only bounded, compressed previews are stored in Room. Notification pictures are read live. */
fun contactThumbnail(resolver: ContentResolver, uri: Uri): ByteArray? =
    readContactPhoto(resolver, uri, 450)?.let { bitmap ->
        try {
            ByteArrayOutputStream().use { bytes ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, bytes)
                bytes.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
