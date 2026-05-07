package com.attendance.biometric.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.attendance.biometric.data.db.AppDatabase
import com.attendance.biometric.data.repository.UserRepository
import com.attendance.biometric.databinding.ActivitySetPasswordBinding
import com.attendance.biometric.utils.ValidationUtils
import kotlinx.coroutines.launch

class SetPasswordActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_NAME  = "extra_name"
        const val EXTRA_EMAIL = "extra_email"
    }

    private lateinit var binding: ActivitySetPasswordBinding

    private val viewModel: SetPasswordViewModel by viewModels {
        SetPasswordVMFactory(UserRepository(AppDatabase.getInstance(this).userDao()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val name  = intent.getStringExtra(EXTRA_NAME)  ?: ""
        val email = intent.getStringExtra(EXTRA_EMAIL) ?: ""
        binding.tvEmailDisplay.text = "Creating account for\n$email"

        binding.btnCreateAccount.setOnClickListener {
            val pw  = binding.etPassword.text.toString()
            val cpw = binding.etConfirmPassword.text.toString()
            var ok  = true

            if (!ValidationUtils.isValidPassword(pw)) {
                binding.tilPassword.error = "Password must be at least 8 characters"; ok = false
            } else binding.tilPassword.error = null

            if (!ValidationUtils.passwordsMatch(pw, cpw)) {
                binding.tilConfirmPassword.error = "Passwords do not match"; ok = false
            } else binding.tilConfirmPassword.error = null

            if (ok) viewModel.signUp(name, email, pw)
        }

        viewModel.result.observe(this) { result ->
            when (result) {
                "SUCCESS" -> {
                    Toast.makeText(this, "Account created! Please sign in.", Toast.LENGTH_LONG).show()
                    startActivity(
                        Intent(this, SignInActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                }
                "EMAIL_TAKEN" -> Toast.makeText(this, "Email already registered.", Toast.LENGTH_SHORT).show()
                else         -> Toast.makeText(this, "Sign up failed. Try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

class SetPasswordViewModel(private val repo: UserRepository) : ViewModel() {
    val result = MutableLiveData<String>()

    fun signUp(name: String, email: String, password: String) {
        viewModelScope.launch {
            val id = repo.signUp(name, email, password)
            result.postValue(when {
                id == -1L -> "EMAIL_TAKEN"
                id > 0L   -> "SUCCESS"
                else      -> "ERROR"
            })
        }
    }
}

class SetPasswordVMFactory(private val repo: UserRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return SetPasswordViewModel(repo) as T
    }
}
