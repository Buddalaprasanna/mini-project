package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SessionStatus {
    ACTIVE,
    PAUSED,
    STOPPED
}

@Entity(
    tableName = "attendance_sessions",
    indices = [Index(value = ["dateKey"]), Index(value = ["status"])]
)
data class AttendanceSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val classFilter: String,
    val dateKey: String,
    val startedAt: Long,
    val pausedAt: Long? = null,
    val endedAt: Long? = null,
    val status: SessionStatus = SessionStatus.ACTIVE,
    val unknownFaceCount: Int = 0,
    val teacherId: Long? = null,
    val teacherCode: String = "",
    val teacherName: String = "",
    val subject: String = "",
    val teacherVerifiedByFace: Boolean = false
)
