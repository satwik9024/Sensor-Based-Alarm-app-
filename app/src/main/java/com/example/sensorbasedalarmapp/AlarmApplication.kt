package com.example.sensorbasedalarmapp

import android.app.Application
import com.example.sensorbasedalarmapp.database.AlarmDatabase

class AlarmApplication : Application() {
    val database: AlarmDatabase by lazy { AlarmDatabase.getInstance(this) }
} 