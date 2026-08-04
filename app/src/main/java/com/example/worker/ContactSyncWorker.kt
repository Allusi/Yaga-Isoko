package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.service.ContactManager
import com.example.data.repository.YagaRepository
import com.example.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactSyncWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        return@withContext try {
            Log.d("ContactSyncWorker", "Starting contact sync...")
            val contactManager = ContactManager(appContext)
            val phoneNumbers = contactManager.getLocalPhoneNumbers()
            
            if (phoneNumbers.isNotEmpty()) {
                val db = AppDatabase.getDatabase(appContext)
                val repository = YagaRepository(db)
                val appContacts = repository.syncContacts(phoneNumbers)
                Log.d("ContactSyncWorker", "Synced ${appContacts.size} contacts on Yaga Isoko.")
            }
            Result.success()
        } catch (e: SecurityException) {
            Log.e("ContactSyncWorker", "Missing permissions", e)
            Result.failure()
        } catch (e: Exception) {
            Log.e("ContactSyncWorker", "Error syncing contacts", e)
            Result.retry()
        }
    }
}
