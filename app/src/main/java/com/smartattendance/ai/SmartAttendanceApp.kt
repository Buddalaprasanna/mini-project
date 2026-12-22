package com.smartattendance.ai

import android.app.Application
import com.smartattendance.ai.attendance.AttendanceSessionManager
import com.smartattendance.ai.auth.AuthSessionManager
import com.smartattendance.ai.data.local.SmartAttendanceDatabase
import com.smartattendance.ai.data.preferences.AppSettingsStore
import com.smartattendance.ai.data.repository.AttendanceRepository
import com.smartattendance.ai.data.repository.BackupRepository
import com.smartattendance.ai.data.repository.StudentRepository
import com.smartattendance.ai.data.repository.TeacherRepository
import com.smartattendance.ai.export.AttendanceExporter
import com.smartattendance.ai.ml.FaceDetectorService
import com.smartattendance.ai.ml.FaceMatcher
import com.smartattendance.ai.ml.FaceRecognitionEngine
import com.smartattendance.ai.security.KeystoreEmbeddingCipher

class AppContainer(application: Application) {
    private val appContext = application.applicationContext

    val database: SmartAttendanceDatabase by lazy {
        SmartAttendanceDatabase.getInstance(appContext)
    }
    val embeddingCipher by lazy { KeystoreEmbeddingCipher() }
    val settingsStore by lazy { AppSettingsStore(appContext) }

    val studentRepository by lazy {
        StudentRepository(database.studentDao(), embeddingCipher)
    }
    val teacherRepository by lazy {
        TeacherRepository(database.teacherDao(), embeddingCipher)
    }
    val attendanceRepository by lazy {
        AttendanceRepository(database.attendanceDao())
    }
    val backupRepository by lazy {
        BackupRepository(appContext, database, embeddingCipher)
    }

    val faceDetectorService by lazy { FaceDetectorService() }
    val faceRecognitionEngine by lazy { FaceRecognitionEngine(appContext) }
    val faceMatcher by lazy { FaceMatcher() }

    val attendanceSessionManager by lazy {
        AttendanceSessionManager(attendanceRepository)
    }
    val authSessionManager by lazy { AuthSessionManager() }
    val attendanceExporter by lazy { AttendanceExporter() }
}

class SmartAttendanceApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        container.faceDetectorService.close()
        container.faceRecognitionEngine.close()
    }
}
