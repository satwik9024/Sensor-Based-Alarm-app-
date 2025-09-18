package com.example.sensorbasedalarmapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.sensorbasedalarmapp.database.AlarmHistory
import com.example.sensorbasedalarmapp.database.AlarmAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "ALARM_CHANNEL"
        const val NOTIFICATION_ID = 1
        private const val TAG = "AlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "AlarmReceiver.onReceive called with action: ${intent.action}")
        
        // Handle boot completed
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || 
            intent.action == "android.intent.action.QUICKBOOT_POWERON" ||
            intent.action == "android.intent.action.MY_PACKAGE_REPLACED") {
            Log.d(TAG, "Boot completed received, rescheduling alarms")
            // Reschedule alarms from database
            return
        }
        
        // Acquire a wake lock to ensure the alarm can complete
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "SensorBasedAlarmApp::AlarmWakeLock"
        )
        wakeLock.acquire(10*60*1000L /*10 minutes*/)
        
        try {
            val label = intent.getStringExtra("ALARM_LABEL") ?: "Alarm"
            val vibration = intent.getBooleanExtra("VIBRATION", true)
            val sound = intent.getBooleanExtra("SOUND", true)
            val dismissMethod = intent.getStringExtra("DISMISS_METHOD") ?: "Shake Phone"
            
            Log.d(TAG, "Alarm triggered: $label, vibration: $vibration, sound: $sound, dismissMethod: $dismissMethod")

            // Create notification channel for Android O and above
            createNotificationChannel(context)

            // Start alarm activity for dismissal
            val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                putExtra("ALARM_LABEL", label)
                putExtra("DISMISS_METHOD", dismissMethod)
                putExtra("VIBRATION", vibration)
                putExtra("SOUND", sound)
            }

            val fullScreenPendingIntent = PendingIntent.getActivity(
                context, 0, fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Build notification
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm_on)
                .setContentTitle(label)
                .setContentText("Time to wake up!")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(fullScreenPendingIntent, true)
                .setAutoCancel(true)
                .setOngoing(true)

            if (sound) {
                val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                notification.setSound(alarmSound)
            }

            // Show notification
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification.build())

            // Start the alarm activity
            context.startActivity(fullScreenIntent)

            // Save alarm trigger to history using coroutines
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    Log.d(TAG, "Saving alarm history to database")
                    val alarmHistoryDao = (context.applicationContext as AlarmApplication).database.alarmHistoryDao()
                    val alarmHistory = AlarmHistory(
                        alarmLabel = label,
                        triggerTime = System.currentTimeMillis(),
                        dismissMethod = dismissMethod
                    )
                    Log.d(TAG, "Created alarm history entry: label=$label, time=${alarmHistory.triggerTime}, method=$dismissMethod")
                    alarmHistoryDao.insertAlarmHistory(alarmHistory)
                    Log.d(TAG, "Alarm history saved successfully")
                    
                    // Update analytics
                    val today = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    
                    val analyticsDao = (context.applicationContext as AlarmApplication).database.alarmAnalyticsDao()
                    var analytics = analyticsDao.getAnalyticsForDate(today)
                    
                    if (analytics == null) {
                        analytics = AlarmAnalytics(date = today)
                        analyticsDao.insertAnalytics(analytics)
                    }
                    
                    analytics = analytics.copy(alarmsTriggered = analytics.alarmsTriggered + 1)
                    analyticsDao.updateAnalytics(analytics)
                    
                    // Verify the save by reading back
                    val savedHistory = alarmHistoryDao.getAllAlarmHistory()
                    Log.d(TAG, "Current history count: ${savedHistory.size}")
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving alarm history: ${e.message}", e)
                    e.printStackTrace()
                }
            }
        } finally {
            // Release the wake lock
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Alarm Channel"
            val descriptionText = "Channel for Alarm notifications"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableVibration(true)
                enableLights(true)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}