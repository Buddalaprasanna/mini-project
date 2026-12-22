package com.smartattendance.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.SessionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {

    @Insert
    suspend fun insertSession(session: AttendanceSessionEntity): Long

    @Update
    suspend fun updateSession(session: AttendanceSessionEntity)

    @Query("SELECT * FROM attendance_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): AttendanceSessionEntity?

    @Query("SELECT * FROM attendance_sessions WHERE id = :sessionId")
    fun observeSessionById(sessionId: Long): Flow<AttendanceSessionEntity?>

    @Query("SELECT * FROM attendance_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startedAt DESC LIMIT 1")
    suspend fun getOpenSession(): AttendanceSessionEntity?

    @Query("SELECT * FROM attendance_sessions ORDER BY startedAt DESC")
    fun observeAllSessions(): Flow<List<AttendanceSessionEntity>>

    @Query("SELECT * FROM attendance_sessions ORDER BY startedAt DESC")
    suspend fun getAllSessions(): List<AttendanceSessionEntity>

    @Query("UPDATE attendance_sessions SET unknownFaceCount = unknownFaceCount + 1 WHERE id = :sessionId")
    suspend fun incrementUnknownFaceCount(sessionId: Long)

    @Query("UPDATE attendance_sessions SET status = :status, endedAt = :endedAt WHERE status IN ('ACTIVE', 'PAUSED')")
    suspend fun closeAllOpenSessions(status: SessionStatus = SessionStatus.STOPPED, endedAt: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRecord(record: AttendanceRecordEntity): Long

    @Query("SELECT * FROM attendance_records WHERE sessionId = :sessionId ORDER BY markedAt DESC")
    fun observeRecordsForSession(sessionId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE sessionId = :sessionId ORDER BY markedAt DESC")
    suspend fun getRecordsForSession(sessionId: Long): List<AttendanceRecordEntity>

    @Query("SELECT * FROM attendance_records ORDER BY markedAt DESC")
    fun observeAllRecords(): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records ORDER BY markedAt DESC")
    suspend fun getAllRecords(): List<AttendanceRecordEntity>

    @Query("SELECT * FROM attendance_records WHERE dateKey = :dateKey ORDER BY markedAt DESC")
    fun observeRecordsByDate(dateKey: String): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE studentId = :studentId ORDER BY markedAt DESC")
    fun observeRecordsForStudent(studentId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_sessions WHERE UPPER(teacherCode) = UPPER(:teacherCode) ORDER BY startedAt DESC")
    fun observeSessionsForTeacher(teacherCode: String): Flow<List<AttendanceSessionEntity>>

    @Query("SELECT COUNT(DISTINCT studentId) FROM attendance_records WHERE dateKey = :dateKey")
    fun observeTodayPresentStudentCount(dateKey: String): Flow<Int>

    @Query("DELETE FROM attendance_records WHERE id = :recordId")
    suspend fun deleteRecordById(recordId: Long)

    @Query("DELETE FROM attendance_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("DELETE FROM attendance_records")
    suspend fun deleteAllRecords()

    @Query("DELETE FROM attendance_sessions")
    suspend fun deleteAllSessions()
}
