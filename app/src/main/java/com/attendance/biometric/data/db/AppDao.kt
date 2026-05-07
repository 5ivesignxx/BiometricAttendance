package com.attendance.biometric.data.db

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.attendance.biometric.data.model.AttendanceRecord
import com.attendance.biometric.data.model.User

@Dao
interface UserDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: User): Long

    @Update
    suspend fun update(user: User)

    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    suspend fun findByEmail(email: String): User?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): User?

    @Query("SELECT * FROM users WHERE email = :email AND passwordHash = :hash LIMIT 1")
    suspend fun findByEmailAndPassword(email: String, hash: String): User?

    // FIX: must be suspend so Room runs it on a background thread
    @Query("UPDATE users SET biometricRegistered = :registered WHERE id = :userId")
    suspend fun updateBiometricStatus(userId: Long, registered: Boolean)
}

@Dao
interface AttendanceDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AttendanceRecord): Long

    @Query("SELECT * FROM attendance_records WHERE userId = :userId ORDER BY timestamp DESC")
    fun getAllForUser(userId: Long): LiveData<List<AttendanceRecord>>

    @Query("SELECT COUNT(*) FROM attendance_records WHERE userId = :userId AND type = :type AND date = :date")
    suspend fun countForDate(userId: Long, type: String, date: String): Int

    @Query("SELECT * FROM attendance_records WHERE userId = :userId AND type = :type ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestOfType(userId: Long, type: String): AttendanceRecord?
}
