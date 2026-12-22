package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "teacher_face_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["teacherId"])]
)
data class TeacherFaceEmbeddingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val teacherId: Long,
    val encryptedEmbedding: ByteArray,
    val dimension: Int,
    val qualityScore: Float,
    val createdAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TeacherFaceEmbeddingEntity) return false
        return id == other.id &&
            teacherId == other.teacherId &&
            encryptedEmbedding.contentEquals(other.encryptedEmbedding) &&
            dimension == other.dimension &&
            qualityScore == other.qualityScore &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + teacherId.hashCode()
        result = 31 * result + encryptedEmbedding.contentHashCode()
        result = 31 * result + dimension
        result = 31 * result + qualityScore.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}
