# Smart Attendance AI — Android Mobile Application

Native offline Android application (**Kotlin + Jetpack Compose + CameraX + ML Kit Face Detection + MobileFaceNet via LiteRT + Room SQLite**) for real-time AI-based facial recognition and attendance management.

---

## 1. Architecture Overview

The app follows a clean, offline-first layered architecture:

1. **Presentation (`ui/screens`, `ui/navigation`, `ui/components`, `viewmodel`)**:
   - 7 Jetpack Compose Material 3 screens (`HomeDashboardScreen`, `RegisterStudentScreen`, `ManageStudentsScreen`, `LiveAttendanceScreen`, `AttendanceHistoryScreen`, `ReportsScreen`, `SettingsScreen`) backed by `StateFlow` ViewModels.
2. **Computer Vision & On-Device ML (`ml/`)**:
   - **Registration pipeline**: `ImageUtils` (EXIF-aware decode) → `FaceDetectorService` (ML Kit `PERFORMANCE_MODE_ACCURATE`, single-face check, minimum pixel size, yaw/roll pose check) → `FaceAlignment` (eye-landmark roll leveling + `112×112` crop) → `FaceRecognitionEngine` (MobileFaceNet `.tflite` via LiteRT `CompiledModel`, RGB `(x - 128) / 128` normalization → `192`-D L2-normalized embedding).
   - **Live camera pipeline**: CameraX `Preview` + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, configurable frame interval throttle) → ML Kit `FaceDetection` (`enableTracking()`, multi-face) → `FaceAlignment` → `FaceRecognitionEngine` → `FaceMatcher` (cosine similarity against Room profiles with `CONFIRMED` / `UNCERTAIN` / `UNKNOWN` tiers + runner-up margin check) → `TemporalConsistencyTracker` (requires `N` consecutive matching frames before auto-marking).
3. **Attendance & Export (`attendance/`, `export/`)**:
   - `AttendanceSessionManager`: `Start / Pause / Resume / Stop` state machine, session-scoped deduplication, live stats (`Total Registered`, `Recognized`, `Present`, `Unknown Faces`), and manual verification queue for uncertain matches.
   - `AttendanceExporter`: Exports filtered records to `.csv` and `.xlsx` (via `org.dhatim:fastexcel`) and shares via `FileProvider`.
4. **Persistence & Security (`data/local`, `data/repository`, `security/`)**:
   - Room SQLite (`students`, `face_embeddings`, `attendance_sessions`, `attendance_records`) with foreign-key cascades and unique `(sessionId, studentId)` and `usn` indexes.
   - Facial embeddings are encrypted at rest with **Android Keystore AES-256-GCM** (`KeystoreEmbeddingCipher`).
   - Optional **Admin PIN lock** (salted SHA-256), explicit registration **consent tracking**, JSON **backup/restore**, and **no `INTERNET` permission** in `AndroidManifest.xml`.

---

## 2. Pretrained Model Placement

- **File**: `app/src/main/assets/mobilefacenet.tflite` (included in the project)
- **Model Specs**:
  - Input tensor: `[1, 112, 112, 3]` RGB `float32`, normalized via `(pixel - 128.0f) / 128.0f`
  - Output tensor: `[1, 192]` `float32` facial embedding (L2-normalized by `EmbeddingMath`)
- **Gradle configuration**: `app/build.gradle.kts` sets `androidResources { noCompress += listOf("tflite") }` so LiteRT can load the model uncompressed from assets.
- **Re-downloading / replacing**:
  If you ever replace the model, place a compatible `112×112` RGB MobileFaceNet `.tflite` at `app/src/main/assets/mobilefacenet.tflite`. (Current model sourced from `MCarlomagno/FaceRecognitionAuth` `assets/mobilefacenet.tflite`).

---

## 3. Threshold Calibration Guide (Do Not Hardcode Blindly)

Cosine similarity thresholds depend on your device's camera sensor, classroom lighting, and registration photo quality. Never rely on an uncalibrated number for production attendance:

1. **Collect calibration data**: Register at least 5–10 people with 3–4 photos each under realistic lighting/poses.
2. **Run Empirical Analysis**: Open **Settings → Threshold Calibration Tool → Analyze Database**. The app computes:
   - **Genuine pairs** (same student across different registration photos): `min` and `mean` cosine similarity.
   - **Impostor pairs** (different students): `max` and `mean` cosine similarity.
3. **Pairwise Live Photo Test**: Use **Settings → Test 2 Photos** to inspect cosine similarity and Euclidean distance between any two photos (e.g., bright vs dim lighting, glasses on vs off, similar-looking individuals).
4. **Set Bands**:
   - Place **Uncertain Threshold** just above the maximum impostor score (`impostorMax`).
   - Place **Confirmed Threshold** safely between `impostorMax` and `genuineMin` (with **Minimum Margin** `≥ 0.05` when lookalikes exist).
   - Anything falling in `[Uncertain, Confirmed)` is flagged for **Manual Verification** instead of auto-marking.

---

## 4. Build, Test, and Install Commands

### Prerequisites
- JDK 17+ (tested with JDK 24)
- Android SDK (API 37 platform, Build Tools 36.0.0)
- Set `sdk.dir` in `local.properties` if opening on another machine.

### Run Unit Tests
```powershell
.\gradlew.bat :app:testDebugUnitTest
```

### Build Installable Debug APK
```powershell
.\gradlew.bat :app:assembleDebug
```
Output APK path:
`app/build/outputs/apk/debug/app-debug.apk`

### Install on Physical Android Phone via ADB
1. Enable **Developer Options** and **USB Debugging** on your Android 8.0+ (API 26+) phone.
2. Connect via USB and verify device detection:
   ```powershell
   adb devices
   ```
3. Install the APK:
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```

---

## 5. Practical Physical-Device Testing Protocol

Test the installed APK across these scenarios before classroom deployment:
1. **Lighting Variations**: Bright daylight, indoor fluorescent, dim backlighting — verify `CONFIRMED` matches stay stable and adjust **Frame Analysis Interval** / thresholds if needed.
2. **Head Pose & Alignment**: Test ±20° yaw/tilt; confirm registration rejects extreme side profiles (`>32°`) and live recognition stabilizes over 3 consecutive frames (`TemporalConsistencyTracker`).
3. **Camera Distance**: Test at 0.5m, 1.2m, and 2.0m; verify multiple faces in a single frame each receive independent bounding boxes and USN labels.
4. **Similar-Looking People / Impostors**: Register lookalikes or test an unregistered person; verify `"Unknown Person"` appears for unregistered faces and ambiguous candidates drop to **Manual Verification** via `minConfidenceMargin`.
5. **Persistence & Export**: Kill and reopen the app to verify Room persistence, then test **Reports → Save CSV / Save Excel (.xlsx)** and **Settings → Backup / Restore JSON**.
