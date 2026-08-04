package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey val callId: String,
    val participantId: String,
    val participantName: String,
    val participantPhone: String,
    val timestamp: Long,
    val durationSeconds: Int,
    val type: String, // VOICE or VIDEO
    val direction: String // INCOMING, OUTGOING, MISSED
)
