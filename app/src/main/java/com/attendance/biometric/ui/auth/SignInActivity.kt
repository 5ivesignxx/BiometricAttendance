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
import com.attendance.biometric.data.model.User
import com.attendance.biometric.data.repository.UserRepository
import com.attendance.biometric.databinding.ActivitySignInBinding
import com.attendance.biometric.ui.home.HomeActivity
import com.attendance.biometric.utils.SessionManager
import com.attendance.biometric.utils.ValidationUtils
import kotlinx.coroutines.launch

class SignInActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignInBinding

    private val viewModel: SignInViewModel by viewModels {
        SignInVMFactory(UserRepository(AppDatabase.getInstance(this).userDao()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignInBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSignIn.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val pw    = binding.etPassword.text.toString()
            var ok    = true

            binding.tilEmail.error    = null
            binding.tilPassword.error = null

            if (!ValidationUtils.isValidEmail(email)) {
                binding.tilEmail.error = "Please enter a valid email address"; ok = false
            }
            if (pw.isEmpty()) {
                binding.tilPassword.error = "Password is required"; ok = false
            }
            if (ok) viewModel.signIn(email, pw)
        }

        binding.tvSignUp.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
        }

        viewModel.user.observe(this) { user ->
            if (user != null) {
                SessionManager.getInstance(this).saveSession(user.id, user.name, user.email)
                Toast.makeText(this, "Welcome, ${user.name}!", Toast.LENGTH_SHORT).show()
                startActivity(
                    Intent(this, HomeActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            } else {
                binding.tilPassword.error = "Invalid email or password"
            }
        }
    }
}

class SignInViewModel(private val repo: UserRepository) : ViewModel() {
    val user = MutableLiveData<User?>()

    fun signIn(email: String, password: String) {
        viewModelScope.launch { user.postValue(repo.signIn(email, password)) }
    }
}

class SignInVMFactory(private val repo: UserRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return SignInViewModel(repo) as T
    }
}
