package com.example.sensorbasedalarmapp

import android.app.NotificationManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Vibrator
import android.os.VibrationEffect
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlin.random.Random
import com.example.sensorbasedalarmapp.database.AlarmHistory
import com.example.sensorbasedalarmapp.database.AlarmAnalytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class AlarmActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var vibrator: Vibrator
    private var ringtone: Ringtone? = null
    private var lastShakeTime: Long = 0
    private var lastX = 0f
    private var lastY = 0f
    private var lastZ = 0f
    private val shakeThreshold = 800
    
    private lateinit var puzzleContainer: View
    private lateinit var puzzleText: TextView
    private lateinit var puzzleAnswer: TextView
    private lateinit var alarmTimeText: TextView
    private lateinit var alarmLabelText: TextView
    private lateinit var shakeInstructions: TextView
    private var currentAnswer = 0
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alarm)
        
        // Keep the screen on while the alarm is active
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        // Initialize views
        puzzleContainer = findViewById(R.id.puzzleContainer)
        puzzleText = findViewById(R.id.puzzleText)
        puzzleAnswer = findViewById(R.id.puzzleAnswer)
        alarmTimeText = findViewById(R.id.alarmTime)
        alarmLabelText = findViewById(R.id.alarmLabel)
        shakeInstructions = findViewById(R.id.shakeInstructions)
        
        // Set current time
        val dateFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
        alarmTimeText.text = dateFormat.format(Date())
        
        // Set alarm label if available
        val label = intent.getStringExtra("ALARM_LABEL") ?: "Alarm"
        alarmLabelText.text = label
        
        // Initialize sensors and vibrator
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        
        // Use the newer API for accessing the vibrator service
        vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        
        // Start continuous vibration if enabled
        val vibration = intent.getBooleanExtra("VIBRATION", true)
        if (vibration) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 500, 500), 0)
            }
        }
        
        // Start alarm sound if enabled
        val sound = intent.getBooleanExtra("SOUND", true)
        if (sound) {
            try {
                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ringtone = RingtoneManager.getRingtone(this, alarmUri)
                ringtone?.let { rt ->
                    rt.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    rt.play()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        // Ensure device has an accelerometer
        if (accelerometer == null) {
            // Handle case where accelerometer is not available
            shakeInstructions.visibility = View.GONE
            setupPuzzleDismissal()
            return
        }
        
        val dismissMethod = intent.getStringExtra("DISMISS_METHOD") ?: "Shake Phone"
        
        when (dismissMethod) {
            "Shake Phone" -> setupShakeDismissal()
            "Solve Puzzle" -> setupPuzzleDismissal()
            else -> setupShakeDismissal() // Default to shake
        }
    }
    
    private fun setupShakeDismissal() {
        puzzleContainer.visibility = View.GONE
        shakeInstructions.visibility = View.VISIBLE
        accelerometer?.let { sensor ->
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }
    
    private fun setupPuzzleDismissal() {
        puzzleContainer.visibility = View.VISIBLE
        shakeInstructions.visibility = View.GONE
        // Generate a simple math puzzle
        val num1 = Random.nextInt(1, 20)
        val num2 = Random.nextInt(1, 20)
        currentAnswer = num1 + num2
        puzzleText.text = "$num1 + $num2 = ?"
        
        // Setup number pad
        for (i in 0..9) {
            findViewById<Button>(resources.getIdentifier("btn$i", "id", packageName))
                .setOnClickListener { appendNumber(i) }
        }
        
        findViewById<Button>(R.id.btnClear).setOnClickListener { puzzleAnswer.text = "" }
        findViewById<Button>(R.id.btnSubmit).setOnClickListener { checkAnswer() }
    }
    
    private fun appendNumber(number: Int) {
        if (puzzleAnswer.text.length < 3) {
            puzzleAnswer.append(number.toString())
        }
    }
    
    private fun checkAnswer() {
        val userAnswer = puzzleAnswer.text.toString().toIntOrNull() ?: return
        if (userAnswer == currentAnswer) {
            dismissAlarm()
        } else {
            puzzleAnswer.text = ""
            // Generate new puzzle
            val num1 = Random.nextInt(1, 20)
            val num2 = Random.nextInt(1, 20)
            currentAnswer = num1 + num2
            puzzleText.text = "$num1 + $num2 = ?"
        }
    }
    
    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val curTime = System.currentTimeMillis()
            if ((curTime - lastShakeTime) > 100) {
                val diffTime = curTime - lastShakeTime
                lastShakeTime = curTime
                
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                
                val speed = Math.abs(x + y + z - lastX - lastY - lastZ) / diffTime * 10000
                
                if (speed > shakeThreshold) {
                    dismissAlarm()
                }
                
                lastX = x
                lastY = y
                lastZ = z
            }
        }
    }
    
    private fun dismissAlarm() {
        // Stop vibration and sound
        vibrator.cancel()
        ringtone?.stop()
        
        // Cancel notification
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(AlarmReceiver.NOTIFICATION_ID)
        
        // Save dismissal time to history using coroutines
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val alarmHistoryDao = (application as AlarmApplication).database.alarmHistoryDao()
                val lastHistory = alarmHistoryDao.getLastAlarmHistory()
                lastHistory?.let {
                    it.dismissTime = System.currentTimeMillis()
                    alarmHistoryDao.updateAlarmHistory(it)
                    
                    // Update analytics
                    val today = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    
                    val analyticsDao = (application as AlarmApplication).database.alarmAnalyticsDao()
                    var analytics = analyticsDao.getAnalyticsForDate(today)
                    
                    if (analytics == null) {
                        analytics = AlarmAnalytics(date = today)
                        analyticsDao.insertAnalytics(analytics)
                    }
                    
                    // Update dismiss method count
                    analytics = when (it.dismissMethod) {
                        "Shake Phone" -> analytics.copy(alarmsDismissedByShake = analytics.alarmsDismissedByShake + 1)
                        "Solve Puzzle" -> analytics.copy(alarmsDismissedByPuzzle = analytics.alarmsDismissedByPuzzle + 1)
                        else -> analytics
                    }
                    
                    // Update average dismiss time
                    val dismissTime = it.dismissTime!! - it.triggerTime
                    val newAverage = if (analytics.averageDismissTime == 0L) {
                        dismissTime
                    } else {
                        (analytics.averageDismissTime + dismissTime) / 2
                    }
                    analytics = analytics.copy(averageDismissTime = newAverage)
                    
                    analyticsDao.updateAnalytics(analytics)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        finish()
    }
    
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not used
    }
    
    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }
    
    override fun onResume() {
        super.onResume()
        if (intent.getStringExtra("DISMISS_METHOD") == "Shake Phone") {
            accelerometer?.let { sensor ->
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Stop vibration and sound when activity is destroyed
        vibrator.cancel()
        ringtone?.stop()
    }
}