package com.smartattendance.ai.data.repository

import com.smartattendance.ai.data.local.dao.AttendanceDao
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.AttendanceStatus
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.ml.RegisteredStudentProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AttendanceRepository(
    private val attendanceDao: AttendanceDao
) {
    fun observeAllSessions(): Flow<List<AttendanceSessionEntity>> = attendanceDao.observeAllSessions()

    fun observeSession(sessionId: Long): Flow<AttendanceSessionEntity?> =
        attendanceDao.observeSessionById(sessionId)

    fun observeRecordsForSession(sessionId: Long): Flow<List<AttendanceRecordEntity>> =
        attendanceDao.observeRecordsForSession(sessionId)

    fun observeAllRecords(): Flow<List<AttendanceRecordEntity>> = attendanceDao.observeAllRecords()

    fun observeRecordsForStudent(studentId: Long): Flow<List<AttendanceRecordEntity>> =
        attendanceDao.observeRecordsForStudent(studentId)

    fun observeSessionsForTeacher(teacherCode: String): Flow<List<AttendanceSessionEntity>> =
        attendanceDao.observeSessionsForTeacher(teacherCode)

    fun observeTodayPresentCount(dateKey: String = todayDateKey()): Flow<Int> =
        attendanceDao.observeTodayPresentStudentCount(dateKey)

    suspend fun getOpenSession(): AttendanceSessionEntity? = withContext(Dispatchers.IO) {
        attendanceDao.getOpenSession()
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
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            attendanceDao.closeAllOpenSessions(SessionStatus.STOPPED, now)
            val dateKey = formatDateKey(now)
            val effectiveTitle = title.trim().ifEmpty { "Attendance $dateKey" }
            val entity = AttendanceSessionEntity(
                title = effectiveTitle,
                classFilter = classFilter.trim(),
                dateKey = dateKey,
                startedAt = now,
                status = SessionStatus.ACTIVE,
                teacherId = teacherId,
                teacherCode = teacherCode.trim().uppercase(),
                teacherName = teacherName.trim(),
                subject = subject.trim(),
                teacherVerifiedByFace = teacherVerifiedByFace
            )
            val id = attendanceDao.insertSession(entity)
            entity.copy(id = id)
        }

    suspend fun pauseSession(sessionId: Long): AttendanceSessionEntity? =
        withContext(Dispatchers.IO) {
            val session = attendanceDao.getSessionById(sessionId) ?: return@withContext null
            if (session.status != SessionStatus.ACTIVE) return@withContext session
            val updated = session.copy(
                status = SessionStatus.PAUSED,
                pausedAt = System.currentTimeMillis()
            )
            attendanceDao.updateSession(updated)
            updated
        }

    suspend fun resumeSession(sessionId: Long): AttendanceSessionEntity? =
        withContext(Dispatchers.IO) {
            val session = attendanceDao.getSessionById(sessionId) ?: return@withContext null
            if (session.status != SessionStatus.PAUSED) return@withContext session
            val updated = session.copy(
                status = SessionStatus.ACTIVE,
                pausedAt = null
            )
            attendanceDao.updateSession(updated)
            updated
        }

    suspend fun stopSession(sessionId: Long): AttendanceSessionEntity? =
        withContext(Dispatchers.IO) {
            val session = attendanceDao.getSessionById(sessionId) ?: return@withContext null
            if (session.status == SessionStatus.STOPPED) return@withContext session
            val updated = session.copy(
                status = SessionStatus.STOPPED,
                endedAt = System.currentTimeMillis()
            )
            attendanceDao.updateSession(updated)
            updated
        }

    suspend fun incrementUnknownFace(sessionId: Long) = withContext(Dispatchers.IO) {
        attendanceDao.incrementUnknownFaceCount(sessionId)
    }

    /**
     * Marks a student present in [sessionId] if the session is ACTIVE and the student
     * has not already been recorded in that session.
     * Returns true if a new record was inserted, false if duplicate or session not active.
     */
    suspend fun markPresent(
        sessionId: Long,
        student: RegisteredStudentProfile,
        recognitionStatus: RecognitionStatus,
        similarityScore: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = withContext(Dispatchers.IO) {
        val session = attendanceDao.getSessionById(sessionId) ?: return@withContext false
        if (session.status != SessionStatus.ACTIVE) return@withContext false

        val record = AttendanceRecordEntity(
            sessionId = sessionId,
            studentId = student.studentId,
            studentUsn = student.usn,
            studentName = student.name,
            department = student.department,
            classSection = student.classSection,
            dateKey = formatDateKey(nowMillis),
            markedAt = nowMillis,
            recognitionStatus = recognitionStatus,
            attendanceStatus = AttendanceStatus.PRESENT,
            similarityScore = similarityScore,
            teacherCode = session.teacherCode,
            teacherName = session.teacherName,
            subject = session.subject
        )
        val insertedId = attendanceDao.insertRecord(record)
        insertedId != -1L
    }

    suspend fun getRecordsForSession(sessionId: Long): List<AttendanceRecordEntity> =
        withContext(Dispatchers.IO) {
            attendanceDao.getRecordsForSession(sessionId)
        }

    suspend fun deleteSession(sessionId: Long) = withContext(Dispatchers.IO) {
        attendanceDao.deleteSessionById(sessionId)
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        fun todayDateKey(): String = LocalDate.now().format(DATE_FORMATTER)

        fun formatDateKey(epochMillis: Long): String =
            Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DATE_FORMATTER)
    }
}
