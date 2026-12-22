package com.smartattendance.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.smartattendance.ai.data.local.entities.TeacherEntity
import com.smartattendance.ai.data.local.entities.TeacherFaceEmbeddingEntity
import kotlinx.coroutines.flow.Flow

data class TeacherWithEmbeddings(
    @Embedded val teacher: TeacherEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "teacherId"
    )
    val embeddings: List<TeacherFaceEmbeddingEntity>
)

@Dao
interface TeacherDao {

    @Transaction
    @Query("SELECT * FROM teachers ORDER BY name COLLATE NOCASE ASC")
    fun observeAllTeachersWithEmbeddings(): Flow<List<TeacherWithEmbeddings>>

    @Transaction
    @Query("SELECT * FROM teachers ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllTeachersWithEmbeddings(): List<TeacherWithEmbeddings>

    @Transaction
    @Query("SELECT * FROM teachers WHERE id = :teacherId")
    suspend fun getTeacherWithEmbeddingsById(teacherId: Long): TeacherWithEmbeddings?

    @Query("SELECT * FROM teachers WHERE UPPER(teacherCode) = UPPER(:teacherCode) LIMIT 1")
    suspend fun getTeacherByCode(teacherCode: String): TeacherEntity?

    @Query("SELECT COUNT(*) FROM teachers")
    fun observeTeacherCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTeacher(teacher: TeacherEntity): Long

    @Update
    suspend fun updateTeacher(teacher: TeacherEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmbeddings(embeddings: List<TeacherFaceEmbeddingEntity>)

    @Query("DELETE FROM teachers WHERE id = :teacherId")
    suspend fun deleteTeacherById(teacherId: Long)

    @Query("DELETE FROM teachers")
    suspend fun deleteAllTeachers()
}
