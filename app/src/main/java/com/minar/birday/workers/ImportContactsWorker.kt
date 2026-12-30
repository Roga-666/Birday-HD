package com.minar.birday.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.minar.birday.persistence.ContactSync
import com.minar.birday.utilities.refreshCalendarDates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Periodically refresh linked birthdays even when the app has not been opened. */
class ImportContactsWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            ContactSync.synchronize(applicationContext)
            refreshCalendarDates(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
