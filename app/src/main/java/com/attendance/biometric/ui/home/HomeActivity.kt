package com.attendance.biometric.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.attendance.biometric.data.db.AppDatabase
import com.attendance.biometric.data.model.AttendanceType
import com.attendance.biometric.data.repository.AttendanceRepository
import com.attendance.biometric.data.repository.UserRepository
import com.attendance.biometric.databinding.ActivityHomeBinding
import com.attendance.biometric.ui.attendance.AttendanceListActivity
import com.attendance.biometric.ui.auth.SignInActivity
import com.attendance.biometric.utils.BiometricHelper
import com.attendance.biometric.utils.LocationUtils
import com.attendance.biometric.utils.SessionManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "HomeActivity"
    }

    private lateinit var binding: ActivityHomeBinding
    private lateinit var session: SessionManager
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private var pendingType: String   = ""
    private var pendingUserId: Long   = -1L
    private var pendingLabel: String  = ""
    private var locationCallback: LocationCallback? = null

    private val viewModel: HomeViewModel by viewModels {
        val db = AppDatabase.getInstance(this)
        HomeVMFactory(UserRepository(db.userDao()), AttendanceRepository(db.attendanceDao()))
    }

    private val locationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                      perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        Log.d(TAG, "Location permission granted: $granted")
        if (granted) startAttendanceFlow(pendingType)
        else         toast("Location permission is required to mark attendance.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")

        // Global uncaught exception handler — logs crash reason before app dies
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(TAG, "UNCAUGHT CRASH on thread ${thread.name}", throwable)
        }

        try {
            binding = ActivityHomeBinding.inflate(layoutInflater)
            setContentView(binding.root)

            session             = SessionManager.getInstance(this)
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

            binding.tvWelcome.text = "Hello, ${session.getUserName()} 👋"
            binding.tvEmail.text   = session.getUserEmail()

            binding.btnCheckIn.setOnClickListener  { requestLocation(AttendanceType.CHECK_IN) }
            binding.btnCheckOut.setOnClickListener { requestLocation(AttendanceType.CHECK_OUT) }
            binding.btnViewAttendance.setOnClickListener {
                startActivity(Intent(this, AttendanceListActivity::class.java))
            }
            binding.btnSignOut.setOnClickListener { confirmSignOut() }

        } catch (e: Exception) {
            Log.e(TAG, "Crash in onCreate", e)
            toast("Startup error: ${e.message}")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Always clean up location updates to avoid leaks/crashes
        locationCallback?.let {
            fusedLocationClient.removeLocationUpdates(it)
            locationCallback = null
        }
    }

    // ─── Location permission ──────────────────────────────────────────────────

    private fun requestLocation(type: String) {
        Log.d(TAG, "requestLocation: $type")
        pendingType = type
        val hasFine   = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (hasFine == PackageManager.PERMISSION_GRANTED || hasCoarse == PackageManager.PERMISSION_GRANTED)
            startAttendanceFlow(type)
        else
            locationLauncher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
    }

    // ─── Attendance flow ──────────────────────────────────────────────────────

    private fun startAttendanceFlow(type: String) {
        Log.d(TAG, "startAttendanceFlow: $type")
        val userId = session.getUserId()
        val label  = if (type == AttendanceType.CHECK_IN) "Check-In" else "Check-Out"
        pendingUserId = userId
        pendingLabel  = label

        viewModel.checkDone(userId, type) { done ->
            Log.d(TAG, "checkDone result: $done")
            runOnUiThread {
                if (done) {
                    toast("You have already completed $label for today.")
                    return@runOnUiThread
                }
                viewModel.isBioRegistered(userId) { registered ->
                    Log.d(TAG, "isBioRegistered: $registered")
                    runOnUiThread {
                        if (!registered) showRegisterDialog(userId, type, label)
                        else             authenticateAndMark(userId, type, label)
                    }
                }
            }
        }
    }

    // ─── Case 1: Register ─────────────────────────────────────────────────────

    private fun showRegisterDialog(userId: Long, type: String, label: String) {
        Log.d(TAG, "showRegisterDialog")
        if (isFinishing || isDestroyed) return

        AlertDialog.Builder(this)
            .setTitle("Register Biometric")
            .setMessage(
                "To mark attendance without touching the office machine, " +
                "this app needs to verify your identity using your phone's " +
                "biometric (fingerprint or face recognition).\n\nTap Register to scan now."
            )
            .setPositiveButton("Register") { _, _ ->
                val config = BiometricHelper.getAuthConfig(this)
                Log.d(TAG, "Auth availability: ${config.availability}")

                when (config.availability) {
                    BiometricHelper.Availability.UNAVAILABLE -> {
                        showInfoDialog("Screen Lock Required",
                            "Please go to:\nSettings → Security → Screen Lock\n\n" +
                            "Set a PIN, then enroll your fingerprint or face.")
                        return@setPositiveButton
                    }
                    BiometricHelper.Availability.NONE_ENROLLED -> {
                        showInfoDialog("No Biometric Enrolled",
                            "Please go to:\nSettings → Security → Fingerprint / Face\n\n" +
                            "Enroll your fingerprint or face, then come back.")
                        return@setPositiveButton
                    }
                    BiometricHelper.Availability.READY -> { /* proceed */ }
                }

                BiometricHelper.showBiometricPrompt(
                    activity  = this,
                    title     = "Register Biometric",
                    subtitle  = "Scan your fingerprint or face to register",
                    onSuccess = {
                        Log.d(TAG, "Biometric registration SUCCESS")
                        runOnUiThread {
                            viewModel.registerBio(userId)
                            toast("✅ Biometric registered!")
                            authenticateAndMark(userId, type, label)
                        }
                    },
                    onError   = { msg ->
                        Log.e(TAG, "Biometric registration ERROR: $msg")
                        runOnUiThread { toast("Registration error: $msg") }
                    },
                    onFailure = {
                        Log.w(TAG, "Biometric registration FAILED (no match)")
                        runOnUiThread { toast("Not recognised. Please try again.") }
                    }
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ─── Case 2: Authenticate ─────────────────────────────────────────────────

    private fun authenticateAndMark(userId: Long, type: String, label: String) {
        Log.d(TAG, "authenticateAndMark: $type")
        if (isFinishing || isDestroyed) return

        if (!BiometricHelper.isAuthAvailable(this)) {
            toast("Authentication not available on this device.")
            return
        }

        BiometricHelper.showBiometricPrompt(
            activity  = this,
            title     = "Confirm Identity",
            subtitle  = "Scan your fingerprint or face to $label",
            onSuccess = {
                Log.d(TAG, "Auth SUCCESS — fetching location")
                runOnUiThread {
                    showLoading(true)
                    fetchLocationAndSave(userId, type, label)
                }
            },
            onError   = { msg ->
                Log.e(TAG, "Auth ERROR: $msg")
                runOnUiThread { toast("Authentication error: $msg") }
            },
            onFailure = {
                Log.w(TAG, "Auth FAILED — face/fingerprint mismatch")
                runOnUiThread { toast("❌ Not recognised. Please try again.") }
            }
        )
    }

    // ─── Location: lastLocation → fresh fix fallback ──────────────────────────

    @SuppressLint("MissingPermission")
    private fun fetchLocationAndSave(userId: Long, type: String, label: String) {
        Log.d(TAG, "fetchLocationAndSave — trying lastLocation")

        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    Log.d(TAG, "lastLocation OK: ${location.latitude}, ${location.longitude}")
                    showLoading(false)
                    processLocation(userId, type, label, location.latitude, location.longitude)
                } else {
                    Log.d(TAG, "lastLocation null — requesting fresh fix")
                    requestFreshLocation(userId, type, label)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "lastLocation failed", e)
                requestFreshLocation(userId, type, label)
            }
    }

    @SuppressLint("MissingPermission")
    private fun requestFreshLocation(userId: Long, type: String, label: String) {
        Log.d(TAG, "requestFreshLocation")
        runOnUiThread { toast("Getting your location, please wait...") }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setWaitForAccurateLocation(false)
            .setMinUpdateIntervalMillis(2000L)
            .setMaxUpdates(1)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                Log.d(TAG, "Fresh location result received")
                locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
                locationCallback = null

                val loc = result.lastLocation
                Log.d(TAG, "Fresh location: $loc")

                runOnUiThread {
                    showLoading(false)
                    if (loc == null) {
                        toast("Could not get location. Ensure GPS is enabled and try again.")
                    } else {
                        processLocation(userId, type, label, loc.latitude, loc.longitude)
                    }
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback!!,
                Looper.getMainLooper()
            )
            Log.d(TAG, "Location update requested successfully")
        } catch (e: Exception) {
            Log.e(TAG, "requestLocationUpdates failed", e)
            runOnUiThread {
                showLoading(false)
                toast("Location error: ${e.message}. Ensure GPS is on.")
            }
        }
    }

    // ─── Process location result ──────────────────────────────────────────────

    private fun processLocation(userId: Long, type: String, label: String, lat: Double, lon: Double) {
        Log.d(TAG, "processLocation: lat=$lat, lon=$lon")
        if (isFinishing || isDestroyed) return

        try {
            val within = LocationUtils.isWithinOfficePerimeter(lat, lon)
            Log.d(TAG, "Within perimeter: $within")

            if (!within) {
                val dist = LocationUtils.distanceBetween(
                    lat, lon,
                    LocationUtils.OFFICE_LATITUDE,
                    LocationUtils.OFFICE_LONGITUDE
                ).toInt()
                val userLoc = "%.5f".format(lat) + ", " + "%.5f".format(lon)
                showInfoDialog(
                    "Outside Office Premises",
                    "You are approximately ${dist}m away from the office.\n\n" +
                    "Attendance can only be marked within " +
                    "${LocationUtils.ALLOWED_RADIUS_METERS.toInt()}m of the office.\n\n" +
                    "Your location: $userLoc\n\n" +
                    "If you are at the office, ask your admin to update the office coordinates in the app."
                )
                return
            }

            viewModel.saveAttendance(userId, type, lat, lon)
            Log.d(TAG, "$label saved successfully")
            toast("✅ $label recorded successfully!")

        } catch (e: Exception) {
            Log.e(TAG, "processLocation error", e)
            toast("Error saving attendance: ${e.message}")
        }
    }

    // ─── UI helpers ───────────────────────────────────────────────────────────

    private fun showLoading(show: Boolean) {
        if (isFinishing || isDestroyed) return
        try {
            binding.btnCheckIn.isEnabled        = !show
            binding.btnCheckOut.isEnabled       = !show
            binding.btnViewAttendance.isEnabled = !show
            binding.progressBar.visibility      = if (show) View.VISIBLE else View.GONE
        } catch (e: Exception) {
            Log.e(TAG, "showLoading error", e)
        }
    }

    private fun showInfoDialog(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun confirmSignOut() {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("Sign Out")
            .setMessage("Are you sure you want to sign out?")
            .setPositiveButton("Sign Out") { _, _ ->
                session.clearSession()
                startActivity(
                    Intent(this, SignInActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun toast(msg: String) {
        if (!isFinishing && !isDestroyed)
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}

// ─── ViewModel ────────────────────────────────────────────────────────────────

class HomeViewModel(
    private val userRepo: UserRepository,
    private val attRepo:  AttendanceRepository
) : ViewModel() {

    fun isBioRegistered(userId: Long, cb: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { userRepo.isBiometricRegistered(userId) }
            cb(result)
        }
    }

    fun registerBio(userId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { userRepo.markBiometricRegistered(userId) }
        }
    }

    fun checkDone(userId: Long, type: String, cb: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { attRepo.hasActionToday(userId, type) }
            cb(result)
        }
    }

    fun saveAttendance(userId: Long, type: String, lat: Double, lon: Double) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { attRepo.recordAttendance(userId, type, lat, lon) }
        }
    }
}

class HomeVMFactory(
    private val userRepo: UserRepository,
    private val attRepo:  AttendanceRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return HomeViewModel(userRepo, attRepo) as T
    }
}
