package com.example.sensorbasedalarmapp.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timeInMillis: Long,
    val label: String,
    val createdAt: Long
)