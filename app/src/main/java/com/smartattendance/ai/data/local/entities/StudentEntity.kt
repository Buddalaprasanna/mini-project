package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "students",
    indices = [
        Index(value = ["usn"], unique = true),
        Index(value = ["department", "classSection"])
    ]
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val usn: String,
    val name: String,
    val department: String,
    val classSection: String,
    val thumbnailPath: String? = null,
    val consentGiven: Boolean = true,
    val consentTimestamp: Long,
    val createdAt: Long,
    val updatedAt: Long
)
