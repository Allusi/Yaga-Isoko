package com.example

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.ContactSyncWorker
import java.util.concurrent.TimeUnit

class YagaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        com.example.data.SupabaseConfig.init(this)
        com.example.util.NotificationHelper.init(this)
        setupContactSyncWorker()
    }

    companion object {
        lateinit var instance: YagaApplication
            private set
    }

    private fun setupContactSyncWorker() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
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
        } catch (e: Exception) {
            android.util.Log.e("YagaApplication", "Failed to setup WorkManager: ${e.message}", e)
        }
    }
}
