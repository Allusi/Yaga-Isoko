package com.example.service

import android.content.Context
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactManager(private val context: Context) {
    suspend fun getLocalPhoneNumbers(): List<String> = withContext(Dispatchers.IO) {
        val phoneNumbers = mutableSetOf<String>()
        try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )
            cursor?.use {
                val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (it.moveToNext()) {
                    val number = it.getString(numberIndex)
                    if (!number.isNullOrBlank()) {
                        // Remove spaces, hyphens, and parentheses
                        val cleanNumber = number.replace(Regex("[\\s\\-\\(\\)]"), "")
                        if (cleanNumber.length >= 8) {
                            phoneNumbers.add(cleanNumber)
                        }
                    }
                }
            }
        } catch (e: SecurityException) {
            // Permission not granted
        }
        phoneNumbers.toList()
    }
}
