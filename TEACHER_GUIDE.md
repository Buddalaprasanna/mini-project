# Smart Attendance AI — Teacher Reference Guide

This quick-reference manual is designed for faculty, lab instructors, and department coordinators operating **Smart Attendance AI** on an Android phone.

---

## 1. Login & First-Time Setup

1. **Login Screen (Shown First on App Launch)**:
   - Choose **Teacher** or **Student**:
     - **Teacher Login**: Sign in using your **Faculty / Teacher ID** (plus Admin PIN if enabled) or tap **Login with Teacher Face**.
     - **Student Login**: Sign in using your **USN / Student ID** or tap **Login with Student Face**.
   - **Student Profile & History**: Logging in as a student opens their personal **Profile & Attendance History** directly (total classes attended, subjects, date/time, conducting teacher, and recognition status) without exposing other students' records or admin settings.
   - **Teacher Profile & Sessions**: Logging in as a teacher opens the full workspace plus the **My Profile** tab showing the teacher's profile and conducted sessions.
   - **First-Time Setup**: On a fresh install, tap **Setup Teacher** (or **Register Student**) on the login screen to create initial profiles, then tap the Logout icon to sign in.

## 2. Initial Classroom & Faculty Setup

1. **Register Teacher Profile (`Teachers & Guide`)**:
   - Open the **Teachers & Guide** screen (from the Home Dashboard button or the school icon in the top bar).
   - Enter **Teacher Full Name**, **Faculty ID** (unique, e.g., `FAC101`), **Department**, **Designation**, and **Subjects**.
   - *(Optional)* Add 2–3 front-facing photos via **Pick Photos** or **Use Camera** if you want **Teacher Face Verification** before starting attendance sessions.
2. **Register Students (`Register` tab)**:
   - Enter **Student Full Name**, **USN / Student ID** (duplicate USNs are blocked automatically), **Department**, and **Class / Section**.
   - Capture or pick **2–4 clear, well-lit, front-facing photos** per student.
   - Photos with no face, multiple faces, very small faces, or extreme head tilt/turn are rejected automatically before saving.
3. **Protect Admin Actions (`Settings` tab)**:
   - Optionally enable **Admin PIN Lock** so only authorized faculty can edit/delete students, change recognition thresholds, or restore backups.

---

## 2. Taking Live Attendance in Class

1. Open the **Live** tab.
2. *(Optional)* Enter a **Session Title** (e.g., `CS-5A Computer Vision Lab`) and **Subject / Course**.
3. Select the **Conducting Teacher** chip—or tap **Verify Teacher Face** to verify the faculty member on camera using MobileFaceNet.
4. Select a **Class / Section** filter (or keep **All Classes**).
5. Tap **Start Camera**, grant Camera permission if prompted, then tap **Start Attendance**.
6. Point the camera toward students (supports **multiple faces in one frame**):
   - **Green Box (`Name + USN`)**: Confirmed match. Marked **PRESENT** automatically after consecutive consistent frames (default: 3 frames). Duplicate entries for the same student within a session are prevented automatically.
   - **Amber Box (`Uncertain`)**: Similarity falls in the review band. Appears under **Manual Verification Required**—visually check the student and tap **✓** to mark present or **✕** to reject. Uncertain matches are **never** auto-recorded.
   - **Red Box (`Unknown Person`)**: Unregistered face or score below uncertain threshold.
7. Use **Pause Attendance**, **Resume Attendance**, and **Stop Attendance** to manage breaks or end the class.

---

## 3. Reviewing History & Exporting Reports (CSV / Excel)

1. Open the **History** tab.
2. Filter attendance records by **Student Name/USN**, **Date**, **Class/Section**, **Teacher**, or **Session**.
3. Tap **Export** (or the **Reports** icon in the top bar) to:
   - **Save CSV** / **Share CSV** (`.csv`)
   - **Save Excel** / **Share Excel** (`.xlsx`, formatted workbook via FastExcel)
4. Every exported row includes:
   `Student Name`, `USN`, `Department`, `Class/Section`, `Date`, `Time Marked Present`, `Session`, `Teacher Name`, `Teacher ID`, `Subject`, `Recognition Status`, `Attendance Status`, `Similarity`.

---

## 4. Calibrating Accuracy for Your Classroom

- Open **Settings → Threshold Calibration Tool**.
- Tap **Analyze Database** to measure genuine (same-student) vs. impostor (different-student) cosine similarity scores on your registered photos, or **Test 2 Photos** to compare any two images.
- Keep **Confirmed Threshold** above the highest impostor score and use **Minimum Margin** (`≥ 0.05`) when lookalikes are enrolled.

---

## 5. Data Backup & Privacy Checklist

- All ML face detection and MobileFaceNet embedding comparisons run **100% on-device**.
- Facial embeddings are encrypted at rest using **Android Keystore AES-256-GCM**.
- Live camera streams are analyzed in memory and never saved as video recordings.
- Periodically export a backup via **Settings → Backup JSON** so student profiles, teacher profiles, and attendance logs can be restored safely on another device.
