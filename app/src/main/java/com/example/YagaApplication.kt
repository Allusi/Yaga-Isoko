package com.example

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.ContactSyncWorker
import java.util.concurrent.TimeUnit

class YagaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        com.example.util.NotificationHelper.init(this)
        setupContactSyncWorker()
    }

    companion object {
        lateinit var instance: YagaApplication
            private set
    }

    private fun setupContactSyncWorker() {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .addContentUriTrigger(android.provider.ContactsContract.Contacts.CONTENT_URI, true)
            .build()

        // Sync contacts every 12 hours
        val syncRequest = PeriodicWorkRequestBuilder<ContactSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "ContactSyncWork",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
    }
}
