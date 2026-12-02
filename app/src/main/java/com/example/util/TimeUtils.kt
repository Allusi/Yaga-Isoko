package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeUtils {

    fun formatLastSeenStatus(isOnline: Boolean, lastSeenTimestamp: Long): String {
        if (isOnline) return "Online"
        if (lastSeenTimestamp <= 0L) return "Offline"
        
        val now = com.example.data.SupabaseConfig.currentServerTimeMillis()
        val diffMs = now - lastSeenTimestamp
        
        if (diffMs < 60_000L) {
            return "Last seen just now"
        }
        
        val diffMins = diffMs / (1000 * 60)
        if (diffMins < 60) {
            return "Last seen $diffMins min${if (diffMins > 1) "s" else ""} ago"
        }
        
        val calNow = Calendar.getInstance()
        val calLastSeen = Calendar.getInstance().apply { timeInMillis = lastSeenTimestamp }
        
        val isToday = calNow.get(Calendar.YEAR) == calLastSeen.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) == calLastSeen.get(Calendar.DAY_OF_YEAR)
                
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val formattedTime = timeFormat.format(Date(lastSeenTimestamp))
        
        if (isToday) {
            return "Last seen today at $formattedTime"
        }
        
        calNow.add(Calendar.DAY_OF_YEAR, -1)
        val isYesterday = calNow.get(Calendar.YEAR) == calLastSeen.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) == calLastSeen.get(Calendar.DAY_OF_YEAR)
                
        if (isYesterday) {
            return "Last seen yesterday at $formattedTime"
        }
        
        val dateFormat = SimpleDateFormat("dd/MM/yyyy 'at' HH:mm", Locale.getDefault())
        return "Last seen " + dateFormat.format(Date(lastSeenTimestamp))
    }
}
