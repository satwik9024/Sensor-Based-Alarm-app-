package com.example.sensorbasedalarmapp.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.Delete
import androidx.room.Update
import androidx.room.TypeConverter
import java.util.Date

@Database(
    entities = [Alarm::class, AlarmHistory::class, AlarmAnalytics::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun alarmHistoryDao(): AlarmHistoryDao
    abstract fun alarmAnalyticsDao(): AlarmAnalyticsDao

    companion object {
        @Volatile
        private var INSTANCE: AlarmDatabase? = null

        fun getInstance(context: Context): AlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "alarm_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val label: String,
    val time: Long,
    val vibration: Boolean,
    val sound: Boolean,
    val dismissMethod: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "alarm_history")
data class AlarmHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val alarmLabel: String,
    val triggerTime: Long,
    var dismissTime: Long? = null,
    val dismissMethod: String
)

@Entity(tableName = "alarm_analytics")
data class AlarmAnalytics(
    @PrimaryKey
    val date: Long = System.currentTimeMillis(),
    val alarmsSet: Int = 0,
    val alarmsTriggered: Int = 0,
    val alarmsDismissedByShake: Int = 0,
    val alarmsDismissedByPuzzle: Int = 0,
    val averageDismissTime: Long = 0
)

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY time ASC")
    suspend fun getAllAlarms(): List<Alarm>

    @Insert
    suspend fun insertAlarm(alarm: Alarm)

    @Delete
    suspend fun deleteAlarm(alarm: Alarm)
}

@Dao
interface AlarmHistoryDao {
    @Query("SELECT * FROM alarm_history ORDER BY triggerTime DESC")
    suspend fun getAllAlarmHistory(): List<AlarmHistory>

    @Query("SELECT * FROM alarm_history ORDER BY triggerTime DESC LIMIT 1")
    suspend fun getLastAlarmHistory(): AlarmHistory?

    @Insert
    suspend fun insertAlarmHistory(alarmHistory: AlarmHistory)

    @Update
    suspend fun updateAlarmHistory(alarmHistory: AlarmHistory)
}

@Dao
interface AlarmAnalyticsDao {
    @Query("SELECT * FROM alarm_analytics ORDER BY date DESC")
    suspend fun getAllAnalytics(): List<AlarmAnalytics>

    @Query("SELECT * FROM alarm_analytics WHERE date >= :startDate AND date <= :endDate")
    suspend fun getAnalyticsForDateRange(startDate: Long, endDate: Long): List<AlarmAnalytics>

    @Insert
    suspend fun insertAnalytics(analytics: AlarmAnalytics)

    @Update
    suspend fun updateAnalytics(analytics: AlarmAnalytics)

    @Query("SELECT * FROM alarm_analytics WHERE date = :date")
    suspend fun getAnalyticsForDate(date: Long): AlarmAnalytics?
}

class Converters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }
}