package com.smartattendance.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.smartattendance.ai.data.local.entities.FaceEmbeddingEntity
import com.smartattendance.ai.data.local.entities.StudentEntity
import kotlinx.coroutines.flow.Flow

data class StudentWithEmbeddings(
    @Embedded val student: StudentEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "studentId"
    )
    val embeddings: List<FaceEmbeddingEntity>
)

@Dao
interface StudentDao {

    @Transaction
    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE ASC")
    fun observeAllStudentsWithEmbeddings(): Flow<List<StudentWithEmbeddings>>

    @Transaction
    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllStudentsWithEmbeddings(): List<StudentWithEmbeddings>

    @Transaction
    @Query("SELECT * FROM students WHERE id = :studentId")
    suspend fun getStudentWithEmbeddingsById(studentId: Long): StudentWithEmbeddings?

    @Query("SELECT * FROM students WHERE UPPER(usn) = UPPER(:usn) LIMIT 1")
    suspend fun getStudentByUsn(usn: String): StudentEntity?

    @Query("SELECT COUNT(*) FROM students")
    fun observeStudentCount(): Flow<Int>

    @Query("SELECT DISTINCT classSection FROM students WHERE classSection != '' ORDER BY classSection ASC")
    fun observeDistinctClasses(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStudent(student: StudentEntity): Long

    @Update
    suspend fun updateStudent(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmbeddings(embeddings: List<FaceEmbeddingEntity>)

    @Query("DELETE FROM face_embeddings WHERE id = :embeddingId")
    suspend fun deleteEmbeddingById(embeddingId: Long)

    @Query("DELETE FROM face_embeddings WHERE studentId = :studentId")
    suspend fun deleteEmbeddingsForStudent(studentId: Long)

    @Query("DELETE FROM students WHERE id = :studentId")
    suspend fun deleteStudentById(studentId: Long)

    @Query("DELETE FROM students")
    suspend fun deleteAllStudents()
}
