package com.attendance.biometric.ui.auth

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.attendance.biometric.R
import com.attendance.biometric.ui.home.HomeActivity
import com.attendance.biometric.utils.SessionManager

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        Handler(Looper.getMainLooper()).postDelayed({
            val next = if (SessionManager.getInstance(this).isLoggedIn())
                Intent(this, HomeActivity::class.java)
            else
                Intent(this, SignInActivity::class.java)
            startActivity(next)
            finish()
        }, 1500)
    }
}
