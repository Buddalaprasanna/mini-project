package com.smartattendance.ai.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.smartattendance.ai.data.local.SmartAttendanceDatabase
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.AttendanceStatus
import com.smartattendance.ai.data.local.entities.FaceEmbeddingEntity
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.data.local.entities.StudentEntity
import com.smartattendance.ai.data.local.entities.TeacherEntity
import com.smartattendance.ai.data.local.entities.TeacherFaceEmbeddingEntity
import com.smartattendance.ai.security.EmbeddingCipher
import com.smartattendance.ai.security.FloatArrayCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class RestoreSummary(
    val studentsRestored: Int,
    val embeddingsRestored: Int,
    val sessionsRestored: Int,
    val recordsRestored: Int
)

/**
 * Exports and restores a portable JSON backup of students, facial embeddings, sessions, and records.
 * Note: Embeddings are decrypted with the current device's Keystore key during export and re-encrypted
 * upon restore so backups remain portable across app reinstalls or device migrations when handled safely.
 */
class BackupRepository(
    private val context: Context,
    private val database: SmartAttendanceDatabase,
    private val embeddingCipher: EmbeddingCipher
) {
    suspend fun exportBackupToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val json = buildBackupJson()
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toString(2).toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Unable to open destination file for backup")
        json.getJSONArray("students").length()
    }

    suspend fun restoreBackupFromUri(uri: Uri, replaceExisting: Boolean): RestoreSummary =
        withContext(Dispatchers.IO) {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("Unable to read backup file")
            restoreFromJsonString(content, replaceExisting)
        }

    suspend fun buildBackupJson(): JSONObject = withContext(Dispatchers.IO) {
        val studentDao = database.studentDao()
        val teacherDao = database.teacherDao()
        val attendanceDao = database.attendanceDao()

        val studentsWithEmbeddings = studentDao.getAllStudentsWithEmbeddings()
        val teachersWithEmbeddings = teacherDao.getAllTeachersWithEmbeddings()
        val sessions = attendanceDao.getAllSessions()
        val records = attendanceDao.getAllRecords()

        val studentsArray = JSONArray()
        for (item in studentsWithEmbeddings) {
            val s = item.student
            val embArray = JSONArray()
            for (emb in item.embeddings) {
                val floatVec = runCatching { embeddingCipher.decrypt(emb.encryptedEmbedding) }.getOrNull()
                    ?: continue
                val rawB64 = Base64.getEncoder().encodeToString(FloatArrayCodec.toBytes(floatVec))
                embArray.put(
                    JSONObject().apply {
                        put("dimension", emb.dimension)
                        put("qualityScore", emb.qualityScore.toDouble())
                        put("createdAt", emb.createdAt)
                        put("vectorBase64", rawB64)
                    }
                )
            }
            studentsArray.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("usn", s.usn)
                    put("name", s.name)
                    put("department", s.department)
                    put("classSection", s.classSection)
                    put("consentGiven", s.consentGiven)
                    put("consentTimestamp", s.consentTimestamp)
                    put("createdAt", s.createdAt)
                    put("updatedAt", s.updatedAt)
                    put("embeddings", embArray)
                }
            )
        }

        val sessionsArray = JSONArray()
        for (session in sessions) {
            sessionsArray.put(
                JSONObject().apply {
                    put("id", session.id)
                    put("title", session.title)
                    put("classFilter", session.classFilter)
                    put("dateKey", session.dateKey)
                    put("startedAt", session.startedAt)
                    put("pausedAt", session.pausedAt ?: JSONObject.NULL)
                    put("endedAt", session.endedAt ?: JSONObject.NULL)
                    put("status", session.status.name)
                    put("unknownFaceCount", session.unknownFaceCount)
                    put("teacherCode", session.teacherCode)
                    put("teacherName", session.teacherName)
                    put("subject", session.subject)
                    put("teacherVerifiedByFace", session.teacherVerifiedByFace)
                }
            )
        }

        val teachersArray = JSONArray()
        for (item in teachersWithEmbeddings) {
            val t = item.teacher
            val embArray = JSONArray()
            for (emb in item.embeddings) {
                val floatVec = runCatching { embeddingCipher.decrypt(emb.encryptedEmbedding) }.getOrNull()
                    ?: continue
                val rawB64 = Base64.getEncoder().encodeToString(FloatArrayCodec.toBytes(floatVec))
                embArray.put(
                    JSONObject().apply {
                        put("dimension", emb.dimension)
                        put("qualityScore", emb.qualityScore.toDouble())
                        put("createdAt", emb.createdAt)
                        put("vectorBase64", rawB64)
                    }
                )
            }
            teachersArray.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("teacherCode", t.teacherCode)
                    put("name", t.name)
                    put("department", t.department)
                    put("designation", t.designation)
                    put("subjects", t.subjects)
                    put("consentGiven", t.consentGiven)
                    put("consentTimestamp", t.consentTimestamp)
                    put("createdAt", t.createdAt)
                    put("updatedAt", t.updatedAt)
                    put("embeddings", embArray)
                }
            )
        }

        val recordsArray = JSONArray()
        for (rec in records) {
            recordsArray.put(
                JSONObject().apply {
                    put("studentUsn", rec.studentUsn)
                    put("studentName", rec.studentName)
                    put("department", rec.department)
                    put("classSection", rec.classSection)
                    put("sessionId", rec.sessionId)
                    put("dateKey", rec.dateKey)
                    put("markedAt", rec.markedAt)
                    put("recognitionStatus", rec.recognitionStatus.name)
                    put("attendanceStatus", rec.attendanceStatus.name)
                    put("similarityScore", rec.similarityScore.toDouble())
                    put("teacherCode", rec.teacherCode)
                    put("teacherName", rec.teacherName)
                    put("subject", rec.subject)
                }
            )
        }

        JSONObject().apply {
            put("schemaVersion", 2)
            put("exportedAt", System.currentTimeMillis())
            put("students", studentsArray)
            put("teachers", teachersArray)
            put("sessions", sessionsArray)
            put("records", recordsArray)
        }
    }

    suspend fun restoreFromJsonString(jsonString: String, replaceExisting: Boolean): RestoreSummary =
        withContext(Dispatchers.IO) {
            val root = JSONObject(jsonString)
            val schemaVersion = root.optInt("schemaVersion", -1)
            require(schemaVersion in 1..2) { "Unsupported backup schema version: $schemaVersion" }

            val studentsArray = root.getJSONArray("students")
            val teachersArray = root.optJSONArray("teachers") ?: JSONArray()
            val sessionsArray = root.getJSONArray("sessions")
            val recordsArray = root.getJSONArray("records")

            var studentsCount = 0
            var embeddingsCount = 0
            var sessionsCount = 0
            var recordsCount = 0

            database.withTransaction {
                val studentDao = database.studentDao()
                val teacherDao = database.teacherDao()
                val attendanceDao = database.attendanceDao()

                if (replaceExisting) {
                    attendanceDao.deleteAllRecords()
                    attendanceDao.deleteAllSessions()
                    studentDao.deleteAllStudents()
                    teacherDao.deleteAllTeachers()
                }

                val usnToStudentId = mutableMapOf<String, Long>()
                val codeToTeacherId = mutableMapOf<String, Long>()
                val oldSessionIdToNewId = mutableMapOf<Long, Long>()

                for (i in 0 until studentsArray.length()) {
                    val obj = studentsArray.getJSONObject(i)
                    val usn = obj.getString("usn").trim().uppercase()
                    val existing = studentDao.getStudentByUsn(usn)
                    val studentId = if (existing != null) {
                        existing.id
                    } else {
                        studentsCount++
                        studentDao.insertStudent(
                            StudentEntity(
                                usn = usn,
                                name = obj.getString("name"),
                                department = obj.getString("department"),
                                classSection = obj.getString("classSection"),
                                thumbnailPath = null,
                                consentGiven = obj.optBoolean("consentGiven", true),
                                consentTimestamp = obj.optLong("consentTimestamp", System.currentTimeMillis()),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                    usnToStudentId[usn] = studentId

                    if (existing == null || replaceExisting) {
                        val embArr = obj.optJSONArray("embeddings") ?: JSONArray()
                        val entities = mutableListOf<FaceEmbeddingEntity>()
                        for (j in 0 until embArr.length()) {
                            val eObj = embArr.getJSONObject(j)
                            val rawBytes = Base64.getDecoder().decode(eObj.getString("vectorBase64"))
                            val floatVec = FloatArrayCodec.fromBytes(rawBytes)
                            entities.add(
                                FaceEmbeddingEntity(
                                    studentId = studentId,
                                    encryptedEmbedding = embeddingCipher.encrypt(floatVec),
                                    dimension = eObj.optInt("dimension", floatVec.size),
                                    qualityScore = eObj.optDouble("qualityScore", 1.0).toFloat(),
                                    createdAt = eObj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                        }
                        if (entities.isNotEmpty()) {
                            studentDao.insertEmbeddings(entities)
                            embeddingsCount += entities.size
                        }
                    }
                }

                for (i in 0 until teachersArray.length()) {
                    val obj = teachersArray.getJSONObject(i)
                    val code = obj.getString("teacherCode").trim().uppercase()
                    val existing = teacherDao.getTeacherByCode(code)
                    val teacherId = existing?.id ?: teacherDao.insertTeacher(
                        TeacherEntity(
                            teacherCode = code,
                            name = obj.getString("name"),
                            department = obj.getString("department"),
                            designation = obj.optString("designation", "Faculty"),
                            subjects = obj.optString("subjects", ""),
                            thumbnailPath = null,
                            consentGiven = obj.optBoolean("consentGiven", true),
                            consentTimestamp = obj.optLong("consentTimestamp", System.currentTimeMillis()),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    codeToTeacherId[code] = teacherId

                    if (existing == null || replaceExisting) {
                        val embArr = obj.optJSONArray("embeddings") ?: JSONArray()
                        val entities = mutableListOf<TeacherFaceEmbeddingEntity>()
                        for (j in 0 until embArr.length()) {
                            val eObj = embArr.getJSONObject(j)
                            val rawBytes = Base64.getDecoder().decode(eObj.getString("vectorBase64"))
                            val floatVec = FloatArrayCodec.fromBytes(rawBytes)
                            entities.add(
                                TeacherFaceEmbeddingEntity(
                                    teacherId = teacherId,
                                    encryptedEmbedding = embeddingCipher.encrypt(floatVec),
                                    dimension = eObj.optInt("dimension", floatVec.size),
                                    qualityScore = eObj.optDouble("qualityScore", 1.0).toFloat(),
                                    createdAt = eObj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                        }
                        if (entities.isNotEmpty()) {
                            teacherDao.insertEmbeddings(entities)
                        }
                    }
                }

                for (i in 0 until sessionsArray.length()) {
                    val obj = sessionsArray.getJSONObject(i)
                    val oldId = obj.getLong("id")
                    val statusName = obj.optString("status", SessionStatus.STOPPED.name)
                    val restoredStatus = runCatching { SessionStatus.valueOf(statusName) }
                        .getOrDefault(SessionStatus.STOPPED)
                    val tCode = obj.optString("teacherCode", "").trim().uppercase()
                    val newId = attendanceDao.insertSession(
                        AttendanceSessionEntity(
                            title = obj.getString("title"),
                            classFilter = obj.optString("classFilter", ""),
                            dateKey = obj.getString("dateKey"),
                            startedAt = obj.getLong("startedAt"),
                            pausedAt = if (obj.isNull("pausedAt")) null else obj.getLong("pausedAt"),
                            endedAt = if (obj.isNull("endedAt")) null else obj.getLong("endedAt"),
                            status = if (restoredStatus == SessionStatus.ACTIVE) SessionStatus.STOPPED else restoredStatus,
                            unknownFaceCount = obj.optInt("unknownFaceCount", 0),
                            teacherId = codeToTeacherId[tCode],
                            teacherCode = tCode,
                            teacherName = obj.optString("teacherName", ""),
                            subject = obj.optString("subject", ""),
                            teacherVerifiedByFace = obj.optBoolean("teacherVerifiedByFace", false)
                        )
                    )
                    oldSessionIdToNewId[oldId] = newId
                    sessionsCount++
                }

                for (i in 0 until recordsArray.length()) {
                    val obj = recordsArray.getJSONObject(i)
                    val usn = obj.getString("studentUsn").trim().uppercase()
                    val studentId = usnToStudentId[usn] ?: continue
                    val oldSessionId = obj.getLong("sessionId")
                    val newSessionId = oldSessionIdToNewId[oldSessionId] ?: continue
                    val recStatus = runCatching {
                        RecognitionStatus.valueOf(obj.optString("recognitionStatus", RecognitionStatus.CONFIRMED.name))
                    }.getOrDefault(RecognitionStatus.CONFIRMED)
                    val attStatus = runCatching {
                        AttendanceStatus.valueOf(obj.optString("attendanceStatus", AttendanceStatus.PRESENT.name))
                    }.getOrDefault(AttendanceStatus.PRESENT)

                    val inserted = attendanceDao.insertRecord(
                        AttendanceRecordEntity(
                            sessionId = newSessionId,
                            studentId = studentId,
                            studentUsn = usn,
                            studentName = obj.getString("studentName"),
                            department = obj.getString("department"),
                            classSection = obj.getString("classSection"),
                            dateKey = obj.getString("dateKey"),
                            markedAt = obj.getLong("markedAt"),
                            recognitionStatus = recStatus,
                            attendanceStatus = attStatus,
                            similarityScore = obj.optDouble("similarityScore", 0.0).toFloat(),
                            teacherCode = obj.optString("teacherCode", ""),
                            teacherName = obj.optString("teacherName", ""),
                            subject = obj.optString("subject", "")
                        )
                    )
                    if (inserted != -1L) recordsCount++
                }
            }

            RestoreSummary(
                studentsRestored = studentsCount,
                embeddingsRestored = embeddingsCount,
                sessionsRestored = sessionsCount,
                recordsRestored = recordsCount
            )
        }
}
