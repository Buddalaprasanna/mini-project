package com.smartattendance.ai.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "face_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["studentId"])]
)
data class FaceEmbeddingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val studentId: Long,
    val encryptedEmbedding: ByteArray,
    val dimension: Int,
    val qualityScore: Float,
    val createdAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FaceEmbeddingEntity) return false
        return id == other.id &&
            studentId == other.studentId &&
            encryptedEmbedding.contentEquals(other.encryptedEmbedding) &&
            dimension == other.dimension &&
            qualityScore == other.qualityScore &&
            createdAt == other.createdAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + studentId.hashCode()
        result = 31 * result + encryptedEmbedding.contentHashCode()
        result = 31 * result + dimension
        result = 31 * result + qualityScore.hashCode()
        result = 31 * result + createdAt.hashCode()
        return result
    }
}
