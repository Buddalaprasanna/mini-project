package com.smartattendance.ai.data.repository

import com.smartattendance.ai.data.local.dao.TeacherDao
import com.smartattendance.ai.data.local.dao.TeacherWithEmbeddings
import com.smartattendance.ai.data.local.entities.TeacherEntity
import com.smartattendance.ai.data.local.entities.TeacherFaceEmbeddingEntity
import com.smartattendance.ai.ml.EmbeddingMath
import com.smartattendance.ai.ml.RegisteredStudentProfile
import com.smartattendance.ai.security.EmbeddingCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class TeacherSummary(
    val id: Long,
    val teacherCode: String,
    val name: String,
    val department: String,
    val designation: String,
    val subjects: String,
    val thumbnailPath: String?,
    val embeddingCount: Int,
    val createdAt: Long,
    val updatedAt: Long
)

class DuplicateTeacherCodeException(code: String) :
    IllegalArgumentException("A teacher with Faculty ID '$code' is already registered.")

class TeacherRepository(
    private val teacherDao: TeacherDao,
    private val embeddingCipher: EmbeddingCipher
) {
    fun observeTeacherSummaries(): Flow<List<TeacherSummary>> =
        teacherDao.observeAllTeachersWithEmbeddings().map { list ->
            list.map { it.toSummary() }
        }

    fun observeTeacherCount(): Flow<Int> = teacherDao.observeTeacherCount()

    fun observeTeacherRecognitionProfiles(): Flow<List<RegisteredStudentProfile>> =
        teacherDao.observeAllTeachersWithEmbeddings().map { list ->
            list.mapNotNull { it.toRecognitionProfileOrNull() }
        }

    suspend fun getTeacherRecognitionProfiles(): List<RegisteredStudentProfile> =
        withContext(Dispatchers.IO) {
            teacherDao.getAllTeachersWithEmbeddings().mapNotNull { it.toRecognitionProfileOrNull() }
        }

    suspend fun getTeacherSummaryByCode(code: String): TeacherSummary? =
        withContext(Dispatchers.IO) {
            val entity = teacherDao.getTeacherByCode(code.trim()) ?: return@withContext null
            teacherDao.getTeacherWithEmbeddingsById(entity.id)?.toSummary()
        }

    suspend fun getTeacherSummaryById(teacherId: Long): TeacherSummary? =
        withContext(Dispatchers.IO) {
            teacherDao.getTeacherWithEmbeddingsById(teacherId)?.toSummary()
        }

    suspend fun registerTeacher(
        teacherCode: String,
        name: String,
        department: String,
        designation: String,
        subjects: String,
        thumbnailPath: String?,
        samples: List<FaceSampleInput>,
        consentGiven: Boolean
    ): Long = withContext(Dispatchers.IO) {
        val cleanCode = teacherCode.trim().uppercase()
        val cleanName = name.trim()
        val cleanDept = department.trim()
        val cleanDesig = designation.trim()
        val cleanSubjects = subjects.trim()

        require(cleanCode.isNotEmpty()) { "Faculty / Teacher ID is required" }
        require(cleanName.isNotEmpty()) { "Teacher name is required" }
        require(cleanDept.isNotEmpty()) { "Department is required" }
        require(cleanDesig.isNotEmpty()) { "Designation is required" }
        if (samples.isNotEmpty()) {
            require(consentGiven) { "Consent is required before storing facial embeddings" }
        }

        if (teacherDao.getTeacherByCode(cleanCode) != null) {
            throw DuplicateTeacherCodeException(cleanCode)
        }

        val now = System.currentTimeMillis()
        val teacherId = teacherDao.insertTeacher(
            TeacherEntity(
                teacherCode = cleanCode,
                name = cleanName,
                department = cleanDept,
                designation = cleanDesig,
                subjects = cleanSubjects,
                thumbnailPath = thumbnailPath,
                consentGiven = consentGiven,
                consentTimestamp = now,
                createdAt = now,
                updatedAt = now
            )
        )

        if (samples.isNotEmpty()) {
            val entities = samples.map { sample ->
                val normalized = EmbeddingMath.l2Normalize(sample.embedding)
                TeacherFaceEmbeddingEntity(
                    teacherId = teacherId,
                    encryptedEmbedding = embeddingCipher.encrypt(normalized),
                    dimension = normalized.size,
                    qualityScore = sample.qualityScore,
                    createdAt = now
                )
            }
            teacherDao.insertEmbeddings(entities)
        }
        teacherId
    }

    suspend fun updateTeacherDetails(
        teacherId: Long,
        teacherCode: String,
        name: String,
        department: String,
        designation: String,
        subjects: String
    ) = withContext(Dispatchers.IO) {
        val existing = teacherDao.getTeacherWithEmbeddingsById(teacherId)?.teacher
            ?: throw IllegalArgumentException("Teacher not found")
        val cleanCode = teacherCode.trim().uppercase()
        val duplicate = teacherDao.getTeacherByCode(cleanCode)
        if (duplicate != null && duplicate.id != teacherId) {
            throw DuplicateTeacherCodeException(cleanCode)
        }
        teacherDao.updateTeacher(
            existing.copy(
                teacherCode = cleanCode,
                name = name.trim(),
                department = department.trim(),
                designation = designation.trim(),
                subjects = subjects.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addFaceSamples(
        teacherId: Long,
        samples: List<FaceSampleInput>,
        newThumbnailPath: String? = null
    ) = withContext(Dispatchers.IO) {
        require(samples.isNotEmpty()) { "No valid face samples provided" }
        val existing = teacherDao.getTeacherWithEmbeddingsById(teacherId)?.teacher
            ?: throw IllegalArgumentException("Teacher not found")
        val now = System.currentTimeMillis()
        val entities = samples.map { sample ->
            val normalized = EmbeddingMath.l2Normalize(sample.embedding)
            TeacherFaceEmbeddingEntity(
                teacherId = teacherId,
                encryptedEmbedding = embeddingCipher.encrypt(normalized),
                dimension = normalized.size,
                qualityScore = sample.qualityScore,
                createdAt = now
            )
        }
        teacherDao.insertEmbeddings(entities)
        teacherDao.updateTeacher(
            existing.copy(
                thumbnailPath = newThumbnailPath ?: existing.thumbnailPath,
                consentGiven = true,
                updatedAt = now
            )
        )
    }

    suspend fun deleteTeacher(teacherId: Long) = withContext(Dispatchers.IO) {
        val existing = teacherDao.getTeacherWithEmbeddingsById(teacherId)?.teacher
        existing?.thumbnailPath?.let { path ->
            runCatching { java.io.File(path).delete() }
        }
        teacherDao.deleteTeacherById(teacherId)
    }

    private fun TeacherWithEmbeddings.toSummary(): TeacherSummary = TeacherSummary(
        id = teacher.id,
        teacherCode = teacher.teacherCode,
        name = teacher.name,
        department = teacher.department,
        designation = teacher.designation,
        subjects = teacher.subjects,
        thumbnailPath = teacher.thumbnailPath,
        embeddingCount = embeddings.size,
        createdAt = teacher.createdAt,
        updatedAt = teacher.updatedAt
    )

    private fun TeacherWithEmbeddings.toRecognitionProfileOrNull(): RegisteredStudentProfile? {
        if (embeddings.isEmpty()) return null
        val decoded = embeddings.mapNotNull { entity ->
            runCatching {
                EmbeddingMath.l2Normalize(embeddingCipher.decrypt(entity.encryptedEmbedding))
            }.getOrNull()
        }
        if (decoded.isEmpty()) return null
        val centroid = EmbeddingMath.averageNormalizedEmbeddings(decoded)
        return RegisteredStudentProfile(
            studentId = teacher.id,
            usn = teacher.teacherCode,
            name = teacher.name,
            department = teacher.department,
            classSection = teacher.designation,
            sampleEmbeddings = decoded,
            centroidEmbedding = centroid
        )
    }
}
