package com.example.sensorbasedalarmapp

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.sensorbasedalarmapp.database.AlarmDatabase
import com.example.sensorbasedalarmapp.database.AlarmHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class HistoryActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyView: TextView
    private val TAG = "HistoryActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        Log.d(TAG, "HistoryActivity created")

        recyclerView = findViewById(R.id.historyRecyclerView)
        emptyView = findViewById(R.id.emptyView)

        recyclerView.layoutManager = LinearLayoutManager(this)
        Log.d(TAG, "Starting to load alarm history")
        loadAlarmHistory()
    }

    private fun loadAlarmHistory() {
        Log.d(TAG, "Loading alarm history")
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Getting database instance")
                val database = AlarmDatabase.getInstance(this@HistoryActivity)
                Log.d(TAG, "Getting alarm history DAO")
                val dao = database.alarmHistoryDao()
                Log.d(TAG, "Querying all alarm history")
                val history = dao.getAllAlarmHistory()
                Log.d(TAG, "Loaded ${history.size} history items")
                
                // Log each history item
                history.forEachIndexed { index, item ->
                    Log.d(TAG, "History item $index: label=${item.alarmLabel}, time=${item.triggerTime}, method=${item.dismissMethod}")
                }

                withContext(Dispatchers.Main) {
                    if (history.isEmpty()) {
                        Log.d(TAG, "No history items found, showing empty view")
                        recyclerView.visibility = View.GONE
                        emptyView.visibility = View.VISIBLE
                    } else {
                        Log.d(TAG, "Setting up RecyclerView with history items")
                        recyclerView.visibility = View.VISIBLE
                        emptyView.visibility = View.GONE
                        recyclerView.adapter = AlarmHistoryAdapter(history)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading alarm history: ${e.message}", e)
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    recyclerView.visibility = View.GONE
                    emptyView.visibility = View.VISIBLE
                    emptyView.text = "Error loading history: ${e.message}"
                }
            }
        }
    }

    private class AlarmHistoryAdapter(private val history: List<AlarmHistory>) :
        RecyclerView.Adapter<AlarmHistoryAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val timeText: TextView = view.findViewById(R.id.triggerTimeText)
            val labelText: TextView = view.findViewById(R.id.labelText)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_alarm_history, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = history[position]
            val dateFormat = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
            holder.timeText.text = dateFormat.format(Date(item.triggerTime))
            holder.labelText.text = item.alarmLabel
        }

        override fun getItemCount() = history.size
    }
} 