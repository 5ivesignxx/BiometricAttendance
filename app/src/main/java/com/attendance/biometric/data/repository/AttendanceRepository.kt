package com.attendance.biometric.data.repository

import androidx.lifecycle.LiveData
import com.attendance.biometric.data.db.AttendanceDao
import com.attendance.biometric.data.model.AttendanceRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AttendanceRepository(private val dao: AttendanceDao) {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    // LiveData is already observed on the main thread — no dispatcher needed here
    fun getAllAttendance(userId: Long): LiveData<List<AttendanceRecord>> =
        dao.getAllForUser(userId)

    suspend fun hasActionToday(userId: Long, type: String): Boolean =
        withContext(Dispatchers.IO) {
            dao.countForDate(userId, type, dateFormat.format(Date())) > 0
        }

    suspend fun recordAttendance(
        userId: Long,
        type: String,
        latitude: Double,
        longitude: Double
    ): Long = withContext(Dispatchers.IO) {
        dao.insert(
            AttendanceRecord(
                userId    = userId,
                type      = type,
                latitude  = latitude,
                longitude = longitude,
                date      = dateFormat.format(Date())
            )
        )
    }
}
