package com.attendance.biometric.utils

import android.util.Patterns
import java.security.MessageDigest

object PasswordUtils {
    fun hash(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

object ValidationUtils {
    fun isValidEmail(email: String): Boolean =
        email.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()

    fun isValidName(name: String): Boolean = name.trim().length >= 2

    fun isValidPassword(password: String): Boolean = password.length >= 8

    fun passwordsMatch(p1: String, p2: String): Boolean = p1 == p2
}

object LocationUtils {

    // ─────────────────────────────────────────────────────────────────────────
    //  IMPORTANT: Replace these with your actual office GPS coordinates.
    //
    //  How to get your coordinates:
    //  1. Open Google Maps
    //  2. Long-press your office building
    //  3. Copy the numbers shown at the top (e.g. 6.4281, 3.4219)
    //  4. Paste them below — first number is LATITUDE, second is LONGITUDE
    //
    //  ALLOWED_RADIUS_METERS: how far from office the employee can be.
    //  200.0 = 200 metres. Increase if your office compound is large.
    // ─────────────────────────────────────────────────────────────────────────
    const val OFFICE_LATITUDE       = 6.72343  // Office latitude
    const val OFFICE_LONGITUDE      = 3.49671  // Office longitude
    const val ALLOWED_RADIUS_METERS = 500.0     // 500 metre perimeter

    fun distanceBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r    = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a    = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                   Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                   Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    }

    fun isWithinOfficePerimeter(lat: Double, lon: Double): Boolean =
        distanceBetween(lat, lon, OFFICE_LATITUDE, OFFICE_LONGITUDE) <= ALLOWED_RADIUS_METERS
}
