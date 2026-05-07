package com.attendance.biometric.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.attendance.biometric.databinding.ActivitySignUpBinding
import com.attendance.biometric.utils.ValidationUtils

class SignUpActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignUpBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignUpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnNext.setOnClickListener { validateAndProceed() }
        binding.tvSignIn.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
            finish()
        }
    }

    private fun validateAndProceed() {
        val name  = binding.etName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        var valid = true

        if (!ValidationUtils.isValidName(name)) {
            binding.tilName.error = "Please enter your full name (at least 2 characters)"
            valid = false
        } else binding.tilName.error = null

        if (email.isEmpty()) {
            binding.tilEmail.error = "Email address is required"
            valid = false
        } else if (!ValidationUtils.isValidEmail(email)) {
            binding.tilEmail.error = "Please enter a valid email address"
            valid = false
        } else binding.tilEmail.error = null

        if (!valid) return

        startActivity(
            Intent(this, SetPasswordActivity::class.java)
                .putExtra(SetPasswordActivity.EXTRA_NAME, name)
                .putExtra(SetPasswordActivity.EXTRA_EMAIL, email)
        )
    }
}
