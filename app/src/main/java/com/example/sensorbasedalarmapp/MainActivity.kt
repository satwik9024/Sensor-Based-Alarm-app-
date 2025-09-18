package com.example.sensorbasedalarmapp

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.sensorbasedalarmapp.database.Alarm
import com.example.sensorbasedalarmapp.database.AlarmAnalytics
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var alarmScheduler: AlarmScheduler
    private lateinit var vibrationSwitch: SwitchMaterial
    private lateinit var soundSwitch: SwitchMaterial
    private lateinit var dismissMethodSpinner: Spinner
    private lateinit var alarmLabelInput: EditText
    private lateinit var setAlarmButton: Button
    private lateinit var viewHistoryButton: FloatingActionButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        try {
            alarmScheduler = AlarmScheduler(this)
            
            // Initialize UI components
            vibrationSwitch = findViewById(R.id.vibrationSwitch)
            soundSwitch = findViewById(R.id.soundSwitch)
            dismissMethodSpinner = findViewById(R.id.dismissMethodSpinner)
            alarmLabelInput = findViewById(R.id.alarmLabelInput)
            setAlarmButton = findViewById(R.id.setAlarmButton)
            viewHistoryButton = findViewById(R.id.viewHistoryButton)

            // Setup dismiss method spinner
            val dismissMethods = arrayOf("Shake Phone", "Solve Puzzle")
            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, dismissMethods)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            dismissMethodSpinner.adapter = adapter

            setAlarmButton.setOnClickListener {
                showTimePicker()
            }

            viewHistoryButton.setOnClickListener {
                startActivity(Intent(this, HistoryActivity::class.java))
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error initializing app: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun showTimePicker() {
        try {
            val calendar = Calendar.getInstance()
            val timePicker = TimePickerDialog(this, { _, hourOfDay, minute ->
                try {
                    val alarmTime = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, hourOfDay)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        
                        // If the time has already passed today, set it for tomorrow
                        if (timeInMillis <= System.currentTimeMillis()) {
                            add(Calendar.DAY_OF_YEAR, 1)
                        }
                    }

                    val label = alarmLabelInput.text.toString().takeIf { it.isNotBlank() } ?: "Alarm"
                    val vibration = vibrationSwitch.isChecked
                    val sound = soundSwitch.isChecked
                    val dismissMethod = dismissMethodSpinner.selectedItem.toString()

                    // Schedule the alarm
                    alarmScheduler.scheduleAlarm(
                        alarmTime.timeInMillis, 
                        label, 
                        vibration, 
                        sound, 
                        dismissMethod
                    )
                    
                    // Save to database using coroutines
                    lifecycleScope.launch(Dispatchers.IO) {
                        try {
                            val alarm = Alarm(
                                0, 
                                label, 
                                alarmTime.timeInMillis, 
                                vibration = vibration, 
                                sound = sound, 
                                dismissMethod = dismissMethod
                            )
                            
                            (application as AlarmApplication).database.alarmDao().insertAlarm(alarm)
                            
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
                            
                            analytics = analytics.copy(alarmsSet = analytics.alarmsSet + 1)
                            analyticsDao.updateAnalytics(analytics)
                            
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@MainActivity, "Alarm set for ${formatTime(hourOfDay, minute)}", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@MainActivity, "Error saving alarm: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Error setting alarm: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true)

            timePicker.show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error showing time picker: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun formatTime(hour: Int, minute: Int): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val hour12 = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
        return String.format("%02d:%02d %s", hour12, minute, amPm)
    }
}
