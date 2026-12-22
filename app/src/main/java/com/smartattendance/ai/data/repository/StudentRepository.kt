package com.smartattendance.ai.data.repository

import com.smartattendance.ai.data.local.dao.StudentDao
import com.smartattendance.ai.data.local.dao.StudentWithEmbeddings
import com.smartattendance.ai.data.local.entities.FaceEmbeddingEntity
import com.smartattendance.ai.data.local.entities.StudentEntity
import com.smartattendance.ai.ml.EmbeddingMath
import com.smartattendance.ai.ml.RegisteredStudentProfile
import com.smartattendance.ai.security.EmbeddingCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class StudentSummary(
    val id: Long,
    val usn: String,
    val name: String,
    val department: String,
    val classSection: String,
    val thumbnailPath: String?,
    val embeddingCount: Int,
    val consentGiven: Boolean,
    val consentTimestamp: Long,
    val createdAt: Long,
    val updatedAt: Long
)

data class FaceSampleInput(
    val embedding: FloatArray,
    val qualityScore: Float
)

class DuplicateUsnException(usn: String) :
    IllegalArgumentException("A student with USN / ID '$usn' is already registered.")

class StudentRepository(
    private val studentDao: StudentDao,
    private val embeddingCipher: EmbeddingCipher
) {
    fun observeStudentSummaries(): Flow<List<StudentSummary>> =
        studentDao.observeAllStudentsWithEmbeddings().map { list ->
            list.map { it.toSummary() }
        }

    fun observeRegisteredProfiles(): Flow<List<RegisteredStudentProfile>> =
        studentDao.observeAllStudentsWithEmbeddings().map { list ->
            list.mapNotNull { it.toProfileOrNull() }
        }

    fun observeStudentCount(): Flow<Int> = studentDao.observeStudentCount()

    fun observeDistinctClasses(): Flow<List<String>> = studentDao.observeDistinctClasses()

    suspend fun getRegisteredProfiles(): List<RegisteredStudentProfile> = withContext(Dispatchers.IO) {
        studentDao.getAllStudentsWithEmbeddings().mapNotNull { it.toProfileOrNull() }
    }

    suspend fun getStudentWithEmbeddings(studentId: Long): StudentWithEmbeddings? =
        withContext(Dispatchers.IO) {
            studentDao.getStudentWithEmbeddingsById(studentId)
        }

    suspend fun getStudentSummaryByUsn(usn: String): StudentSummary? =
        withContext(Dispatchers.IO) {
            val entity = studentDao.getStudentByUsn(usn.trim()) ?: return@withContext null
            studentDao.getStudentWithEmbeddingsById(entity.id)?.toSummary()
        }

    suspend fun getStudentSummaryById(studentId: Long): StudentSummary? =
        withContext(Dispatchers.IO) {
            studentDao.getStudentWithEmbeddingsById(studentId)?.toSummary()
        }

    suspend fun isUsnRegistered(usn: String, excludeStudentId: Long? = null): Boolean =
        withContext(Dispatchers.IO) {
            val normalized = usn.trim()
            if (normalized.isEmpty()) return@withContext false
            val existing = studentDao.getStudentByUsn(normalized)
            existing != null && existing.id != excludeStudentId
        }

    suspend fun registerStudent(
        usn: String,
        name: String,
        department: String,
        classSection: String,
        thumbnailPath: String?,
        samples: List<FaceSampleInput>,
        consentGiven: Boolean
    ): Long = withContext(Dispatchers.IO) {
        val cleanUsn = usn.trim().uppercase()
        val cleanName = name.trim()
        val cleanDept = department.trim()
        val cleanClass = classSection.trim()

        require(cleanUsn.isNotEmpty()) { "USN / Student ID is required" }
        require(cleanName.isNotEmpty()) { "Student name is required" }
        require(cleanDept.isNotEmpty()) { "Department is required" }
        require(cleanClass.isNotEmpty()) { "Class / Section is required" }
        require(consentGiven) { "Consent is required before storing facial data" }
        require(samples.isNotEmpty()) { "At least one valid face sample is required" }

        if (studentDao.getStudentByUsn(cleanUsn) != null) {
            throw DuplicateUsnException(cleanUsn)
        }

        val now = System.currentTimeMillis()
        val studentId = studentDao.insertStudent(
            StudentEntity(
                usn = cleanUsn,
                name = cleanName,
                department = cleanDept,
                classSection = cleanClass,
                thumbnailPath = thumbnailPath,
                consentGiven = true,
                consentTimestamp = now,
                createdAt = now,
                updatedAt = now
            )
        )

        val entities = samples.map { sample ->
            val normalized = EmbeddingMath.l2Normalize(sample.embedding)
            FaceEmbeddingEntity(
                studentId = studentId,
                encryptedEmbedding = embeddingCipher.encrypt(normalized),
                dimension = normalized.size,
                qualityScore = sample.qualityScore,
                createdAt = now
            )
        }
        studentDao.insertEmbeddings(entities)
        studentId
    }

    suspend fun updateStudentDetails(
        studentId: Long,
        usn: String,
        name: String,
        department: String,
        classSection: String
    ) = withContext(Dispatchers.IO) {
        val existing = studentDao.getStudentWithEmbeddingsById(studentId)?.student
            ?: throw IllegalArgumentException("Student not found")
        val cleanUsn = usn.trim().uppercase()
        val duplicate = studentDao.getStudentByUsn(cleanUsn)
        if (duplicate != null && duplicate.id != studentId) {
            throw DuplicateUsnException(cleanUsn)
        }
        studentDao.updateStudent(
            existing.copy(
                usn = cleanUsn,
                name = name.trim(),
                department = department.trim(),
                classSection = classSection.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addFaceSamples(
        studentId: Long,
        samples: List<FaceSampleInput>,
        newThumbnailPath: String? = null
    ) = withContext(Dispatchers.IO) {
        require(samples.isNotEmpty()) { "No valid face samples provided" }
        val existing = studentDao.getStudentWithEmbeddingsById(studentId)?.student
            ?: throw IllegalArgumentException("Student not found")
        val now = System.currentTimeMillis()
        val entities = samples.map { sample ->
            val normalized = EmbeddingMath.l2Normalize(sample.embedding)
            FaceEmbeddingEntity(
                studentId = studentId,
                encryptedEmbedding = embeddingCipher.encrypt(normalized),
                dimension = normalized.size,
                qualityScore = sample.qualityScore,
                createdAt = now
            )
        }
        studentDao.insertEmbeddings(entities)
        studentDao.updateStudent(
            existing.copy(
                thumbnailPath = newThumbnailPath ?: existing.thumbnailPath,
                updatedAt = now
            )
        )
    }

    suspend fun deleteEmbedding(embeddingId: Long) = withContext(Dispatchers.IO) {
        studentDao.deleteEmbeddingById(embeddingId)
    }

    suspend fun deleteStudent(studentId: Long) = withContext(Dispatchers.IO) {
        val existing = studentDao.getStudentWithEmbeddingsById(studentId)?.student
        existing?.thumbnailPath?.let { path ->
            runCatching { java.io.File(path).delete() }
        }
        studentDao.deleteStudentById(studentId)
    }

    private fun StudentWithEmbeddings.toSummary(): StudentSummary = StudentSummary(
        id = student.id,
        usn = student.usn,
        name = student.name,
        department = student.department,
        classSection = student.classSection,
        thumbnailPath = student.thumbnailPath,
        embeddingCount = embeddings.size,
        consentGiven = student.consentGiven,
        consentTimestamp = student.consentTimestamp,
        createdAt = student.createdAt,
        updatedAt = student.updatedAt
    )

    private fun StudentWithEmbeddings.toProfileOrNull(): RegisteredStudentProfile? {
        if (embeddings.isEmpty()) return null
        val decoded = embeddings.mapNotNull { entity ->
            runCatching {
                EmbeddingMath.l2Normalize(embeddingCipher.decrypt(entity.encryptedEmbedding))
            }.getOrNull()
        }
        if (decoded.isEmpty()) return null
        val centroid = EmbeddingMath.averageNormalizedEmbeddings(decoded)
        return RegisteredStudentProfile(
            studentId = student.id,
            usn = student.usn,
            name = student.name,
            department = student.department,
            classSection = student.classSection,
            sampleEmbeddings = decoded,
            centroidEmbedding = centroid
        )
    }
}
