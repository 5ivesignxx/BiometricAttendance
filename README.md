# Biometric Attendance App — Kotlin Android

## Overview
A touchless biometric attendance system built for post-COVID office return.
Employees mark attendance from their personal smartphones using device-native
biometric hardware (fingerprint / face recognition), with GPS verification to
ensure they are physically on-premises.

---

## Architecture

```
MVVM (Model–View–ViewModel) + Repository Pattern
├── UI Layer       →  Activities (View)
├── ViewModel      →  Business logic + LiveData state
├── Repository     →  Single source of truth for data
└── Data Layer     →  Room DB (entities + DAOs)
```

### Package Structure
```
com.attendance.biometric/
├── data/
│   ├── db/
│   │   ├── AppDatabase.kt        ← Room database singleton
│   │   └── AppDao.kt             ← UserDao + AttendanceDao
│   ├── model/
│   │   ├── User.kt               ← User entity (@Entity)
│   │   └── AttendanceRecord.kt   ← Attendance entity (@Entity)
│   └── repository/
│       ├── UserRepository.kt     ← Auth + biometric flag logic
│       └── AttendanceRepository.kt ← Attendance CRUD
├── ui/
│   ├── auth/
│   │   ├── SplashActivity.kt     ← Auto-login routing
│   │   ├── SignUpActivity.kt     ← Name + email form
│   │   ├── SetPasswordActivity.kt← Password setup + DB write
│   │   └── SignInActivity.kt     ← Login with validation
│   ├── home/
│   │   └── HomeActivity.kt       ← Check-in / Check-out / View
│   └── attendance/
│       └── AttendanceListActivity.kt ← RecyclerView history
└── utils/
    ├── Utils.kt                  ← PasswordUtils, ValidationUtils, LocationUtils
    ├── SessionManager.kt         ← SharedPreferences session
    └── BiometricHelper.kt        ← AndroidX BiometricPrompt wrapper
```

---

## Screen Flow

```
SplashActivity
    │
    ├─ [logged in] ──────────────────► HomeActivity
    │                                       │
    └─ [not logged in]                      ├─ Check In  ──► Biometric Flow
            │                               ├─ Check Out ──► Biometric Flow
            ▼                               └─ View Attendance
       SignInActivity ◄──────────────────────────────────────────────┐
            │                                                         │
            ├─ [valid credentials] ──────────────────────────────────►│
            └─ [no account]                                           │
                    │                                                 │
                    ▼                                                 │
             SignUpActivity (Name + Email)                            │
                    │                                                 │
                    ▼                                                 │
             SetPasswordActivity ── [success] ──────────────────────►┘
```

---

## Check-In / Check-Out Decision Tree

```
User taps Check-In or Check-Out
        │
        ▼
[Already done today?] ──YES──► "Already checked in/out today" message
        │ NO
        ▼
[Biometric registered?] ──NO──► Show dialog to register biometric
        │                              │
        │ YES                          ▼
        │                     [BiometricPrompt – Register]
        │                              │
        │                    [Success] ├──► Save biometricRegistered=true in DB
        │                              │    Continue to authentication flow ──►
        │                    [Failed]  └──► Show error
        │
        ▼
[BiometricPrompt – Authenticate]
        │
   [Success] ──► Get GPS location
        │              │
        │         [Within 200m of office?]
        │                 │ YES
        │                 ▼
        │         Save AttendanceRecord ──► Success toast
        │                 │ NO
        │                 └──► "Outside office premises" dialog
        │
   [Failed] ──► "Biometric does not match" message
   [Error]  ──► Show error message
```

---

## Key Technical Decisions

### Biometric Security
- Uses **AndroidX BiometricPrompt** (API 23+), which delegates authentication
  to the device OS. The OS matches the presented biometric against the
  hardware-secured template — **no raw biometric data ever leaves the Secure Enclave**.
- The app stores only a **boolean flag** (`biometricRegistered`) in Room DB,
  confirming the user has consented to use their device biometric.

### Password Security
- Passwords are **never stored in plaintext**.
- Stored as **SHA-256 hash** via `PasswordUtils.hash()`.
- Production recommendation: upgrade to **bcrypt** or **Argon2** (via a
  library like `password4j`) for stronger resistance against brute-force.

### Location Verification
- Uses **FusedLocationProviderClient** (Google Play Services) for best accuracy.
- Office coordinates and allowed perimeter radius are constants in `LocationUtils`.
- **Change `OFFICE_LATITUDE`, `OFFICE_LONGITUDE`, and `ALLOWED_RADIUS_METERS`**
  in `LocationUtils.kt` to match your actual office location.

### Database
- **Room** with two entities: `users` and `attendance_records`.
- Foreign key constraint ensures orphaned records are cleaned up on user deletion.
- Attendance queries use a `date` string column (`yyyy-MM-dd`) for efficient
  daily duplicate checking without timestamp arithmetic.

### Session Management
- `SessionManager` uses **SharedPreferences** to persist the logged-in user's
  ID across app restarts.
- Session is cleared on sign-out.

---

## Setup Instructions

### 1. Clone / Open in Android Studio
Open the project root in **Android Studio Flamingo or later**.

### 2. Configure Office Location
Edit `app/src/main/java/com/attendance/biometric/utils/Utils.kt`:

```kotlin
object LocationUtils {
    const val OFFICE_LATITUDE  = 6.5244   // ← Replace with your office latitude
    const val OFFICE_LONGITUDE = 3.3792   // ← Replace with your office longitude
    const val ALLOWED_RADIUS_METERS = 200.0   // ← Adjust perimeter as needed
}
```

### 3. Permissions
The app requests the following at runtime:
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — for GPS check
- `USE_BIOMETRIC` — for fingerprint/face prompt

### 4. Device Requirements
- Android 6.0+ (API 23)
- Biometric hardware (fingerprint sensor or face unlock)
- At least one biometric credential enrolled in device Settings
- Google Play Services (for FusedLocationProvider)

### 5. Build & Run
```bash
./gradlew assembleDebug
```

---

## Dependencies

| Library | Purpose |
|---|---|
| `androidx.biometric:biometric` | System biometric prompt |
| `androidx.room` | Local SQLite ORM |
| `androidx.lifecycle` | ViewModel + LiveData |
| `com.google.android.gms:play-services-location` | GPS / FusedLocationProvider |
| `kotlinx.coroutines` | Async DB operations |
| `com.google.android.material` | Material UI components |

---

## Limitations & Production Recommendations

1. **Password hashing**: Upgrade from SHA-256 to bcrypt/Argon2 for production.
2. **SSL Pinning**: If a backend API is added, implement certificate pinning.
3. **Biometric flag reset**: Provide an admin flow to reset biometric enrollment
   if an employee changes their device biometric.
4. **Remote backend**: Replace Room with API calls to a company server so
   attendance data is centrally stored and auditable by HR.
5. **ProGuard / R8**: Enable minification and obfuscation for release builds.
6. **Root detection**: Consider adding root/jailbreak detection to prevent
   GPS spoofing on rooted devices.
#   B i o m e t r i c A t t e n d a n c e  
 #   B i o m e t r i c A t t e n d a n c e  
 