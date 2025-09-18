package com.example.sensorbasedalarmapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val TAG = "AlarmScheduler"

    fun scheduleAlarm(
        timeInMillis: Long, 
        label: String, 
        vibration: Boolean = true, 
        sound: Boolean = true, 
        dismissMethod: String = "Shake Phone"
    ) {
        Log.d(TAG, "Scheduling alarm for ${java.util.Date(timeInMillis)}")
        
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "android.intent.action.ALARM_TRIGGER"
            putExtra("ALARM_LABEL", label)
            putExtra("VIBRATION", vibration)
            putExtra("SOUND", sound)
            putExtra("DISMISS_METHOD", dismissMethod)
        }

        // Use a unique request code based on the alarm time
        val requestCode = (timeInMillis / 1000).toInt()

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(timeInMillis, pendingIntent),
                pendingIntent
            )
            Log.d(TAG, "Alarm scheduled successfully with request code: $requestCode")
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling alarm: ${e.message}", e)
            // Fallback to setExactAndAllowWhileIdle
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    timeInMillis,
                    pendingIntent
                )
                Log.d(TAG, "Alarm scheduled with fallback method")
            } catch (e2: Exception) {
                Log.e(TAG, "Error scheduling alarm with fallback: ${e2.message}", e2)
            }
        }
    }
}