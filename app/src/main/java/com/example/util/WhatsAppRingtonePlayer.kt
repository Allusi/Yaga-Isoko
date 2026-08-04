package com.example.util

import android.content.Context
import com.example.service.IncomingCallRingtoneService

class WhatsAppRingtonePlayer(private val context: Context) {

    fun startOutgoingRingtone() {
        IncomingCallRingtoneService.startOutgoingRingtone(context)
    }

    fun startIncomingRingtone() {
        IncomingCallRingtoneService.startIncomingRingtone(context)
    }

    fun stop() {
        IncomingCallRingtoneService.stopRingtone(context)
    }
}
