package com.attendance.biometric.data.repository

import com.attendance.biometric.data.db.UserDao
import com.attendance.biometric.data.model.User
import com.attendance.biometric.utils.PasswordUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UserRepository(private val dao: UserDao) {

    suspend fun signUp(name: String, email: String, password: String): Long =
        withContext(Dispatchers.IO) {
            if (dao.findByEmail(email) != null) return@withContext -1L
            dao.insert(
                User(
                    name         = name,
                    email        = email,
                    passwordHash = PasswordUtils.hash(password)
                )
            )
        }

    suspend fun signIn(email: String, password: String): User? =
        withContext(Dispatchers.IO) {
            dao.findByEmailAndPassword(email, PasswordUtils.hash(password))
        }

    suspend fun findById(id: Long): User? =
        withContext(Dispatchers.IO) { dao.findById(id) }

    suspend fun markBiometricRegistered(userId: Long) =
        withContext(Dispatchers.IO) { dao.updateBiometricStatus(userId, true) }

    suspend fun isBiometricRegistered(userId: Long): Boolean =
        withContext(Dispatchers.IO) { dao.findById(userId)?.biometricRegistered ?: false }
}
