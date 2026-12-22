package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RecognitionStatus {
    CONFIRMED,
    UNCERTAIN_MANUAL
}

enum class AttendanceStatus {
    PRESENT
}

@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = AttendanceSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId", "studentId"], unique = true),
        Index(value = ["dateKey"]),
        Index(value = ["studentId"]),
        Index(value = ["classSection"])
    ]
)
data class AttendanceRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: Long,
    val studentId: Long,
    val studentUsn: String,
    val studentName: String,
    val department: String,
    val classSection: String,
    val dateKey: String,
    val markedAt: Long,
    val recognitionStatus: RecognitionStatus,
    val attendanceStatus: AttendanceStatus = AttendanceStatus.PRESENT,
    val similarityScore: Float,
    val teacherCode: String = "",
    val teacherName: String = "",
    val subject: String = ""
)
