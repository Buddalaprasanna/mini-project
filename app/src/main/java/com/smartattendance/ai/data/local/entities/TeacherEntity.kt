package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "teachers",
    indices = [
        Index(value = ["teacherCode"], unique = true),
        Index(value = ["department"])
    ]
)
data class TeacherEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val teacherCode: String,
    val name: String,
    val department: String,
    val designation: String,
    val subjects: String,
    val thumbnailPath: String? = null,
    val consentGiven: Boolean = true,
    val consentTimestamp: Long,
    val createdAt: Long,
    val updatedAt: Long
)
