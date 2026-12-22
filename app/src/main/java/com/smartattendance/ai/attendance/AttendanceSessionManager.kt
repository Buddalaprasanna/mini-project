package com.smartattendance.ai.attendance

import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.data.repository.AttendanceRepository
import com.smartattendance.ai.ml.RegisteredStudentProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LiveAttendanceStats(
    val totalRegistered: Int = 0,
    val recognizedCount: Int = 0,
    val presentCount: Int = 0,
    val unknownFaceCount: Int = 0
)

/**
 * Coordinates Start / Pause / Resume / Stop attendance session transitions and guarantees
 * duplicate attendance entries are prevented within a session (both in-memory and via Room unique index).
 */
class AttendanceSessionManager(
    private val attendanceRepository: AttendanceRepository
) {
    private val mutex = Mutex()

    private val _activeSession = MutableStateFlow<AttendanceSessionEntity?>(null)
    val activeSession: StateFlow<AttendanceSessionEntity?> = _activeSession.asStateFlow()

    private val markedStudentIds = mutableSetOf<Long>()
    private val recognizedStudentIds = mutableSetOf<Long>()

    suspend fun restoreOpenSessionIfAny(): AttendanceSessionEntity? = mutex.withLock {
        val existing = attendanceRepository.getOpenSession()
        _activeSession.value = existing
        markedStudentIds.clear()
        recognizedStudentIds.clear()
        if (existing != null) {
            val records = attendanceRepository.getRecordsForSession(existing.id)
            records.forEach {
                markedStudentIds.add(it.studentId)
                recognizedStudentIds.add(it.studentId)
            }
        }
        existing
    }

    suspend fun startSession(
        title: String,
        classFilter: String,
        teacherId: Long? = null,
        teacherCode: String = "",
        teacherName: String = "",
        subject: String = "",
        teacherVerifiedByFace: Boolean = false
    ): AttendanceSessionEntity =
        mutex.withLock {
            markedStudentIds.clear()
            recognizedStudentIds.clear()
            val created = attendanceRepository.startSession(
                title = title,
                classFilter = classFilter,
                teacherId = teacherId,
                teacherCode = teacherCode,
                teacherName = teacherName,
                subject = subject,
                teacherVerifiedByFace = teacherVerifiedByFace
            )
            _activeSession.value = created
            created
        }

    suspend fun pauseSession(): AttendanceSessionEntity? = mutex.withLock {
        val current = _activeSession.value ?: return@withLock null
        val updated = attendanceRepository.pauseSession(current.id)
        _activeSession.value = updated
        updated
    }

    suspend fun resumeSession(): AttendanceSessionEntity? = mutex.withLock {
        val current = _activeSession.value ?: return@withLock null
        val updated = attendanceRepository.resumeSession(current.id)
        _activeSession.value = updated
        updated
    }

    suspend fun stopSession(): AttendanceSessionEntity? = mutex.withLock {
        val current = _activeSession.value ?: return@withLock null
        val updated = attendanceRepository.stopSession(current.id)
        _activeSession.value = updated
        updated
    }

    fun isSessionActivelyRecording(): Boolean =
        _activeSession.value?.status == SessionStatus.ACTIVE

    suspend fun recordConfirmedRecognition(
        student: RegisteredStudentProfile,
        similarity: Float,
        manualConfirmation: Boolean = false
    ): Boolean = mutex.withLock {
        val session = _activeSession.value ?: return@withLock false
        if (session.status != SessionStatus.ACTIVE) return@withLock false

        recognizedStudentIds.add(student.studentId)
        if (markedStudentIds.contains(student.studentId)) {
            return@withLock false
        }

        val status = if (manualConfirmation) {
            RecognitionStatus.UNCERTAIN_MANUAL
        } else {
            RecognitionStatus.CONFIRMED
        }

        val inserted = attendanceRepository.markPresent(
            sessionId = session.id,
            student = student,
            recognitionStatus = status,
            similarityScore = similarity
        )
        if (inserted) {
            markedStudentIds.add(student.studentId)
        }
        inserted
    }

    suspend fun noteRecognizedStudent(studentId: Long) = mutex.withLock {
        recognizedStudentIds.add(studentId)
    }

    suspend fun recordUnknownDetection() = mutex.withLock {
        val session = _activeSession.value ?: return@withLock
        if (session.status != SessionStatus.ACTIVE) return@withLock
        attendanceRepository.incrementUnknownFace(session.id)
        _activeSession.value = session.copy(unknownFaceCount = session.unknownFaceCount + 1)
    }

    fun computeStats(
        totalRegistered: Int,
        sessionRecords: List<AttendanceRecordEntity>,
        session: AttendanceSessionEntity?
    ): LiveAttendanceStats {
        val present = sessionRecords.size
        val recognized = maxOf(present, recognizedStudentIds.size)
        return LiveAttendanceStats(
            totalRegistered = totalRegistered,
            recognizedCount = recognized,
            presentCount = present,
            unknownFaceCount = session?.unknownFaceCount ?: 0
        )
    }
}
