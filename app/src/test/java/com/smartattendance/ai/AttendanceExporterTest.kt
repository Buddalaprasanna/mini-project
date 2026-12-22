package com.smartattendance.ai

import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.AttendanceStatus
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.export.AttendanceExporter
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class AttendanceExporterTest {

    private val exporter = AttendanceExporter()

    private val sampleSession = AttendanceSessionEntity(
        id = 10L,
        title = "AI Lab Morning",
        classFilter = "5A",
        dateKey = "2026-12-08",
        startedAt = 1_765_180_000_000L,
        status = SessionStatus.STOPPED,
        teacherId = 1L,
        teacherCode = "FAC101",
        teacherName = "Dr. Sharma",
        subject = "Computer Vision"
    )

    private val sampleRecords = listOf(
        AttendanceRecordEntity(
            id = 1L,
            sessionId = 10L,
            studentId = 1L,
            studentUsn = "1MS22CS001",
            studentName = "Alice, K.",
            department = "CSE",
            classSection = "5A",
            dateKey = "2026-12-08",
            markedAt = 1_765_180_050_000L,
            recognitionStatus = RecognitionStatus.CONFIRMED,
            attendanceStatus = AttendanceStatus.PRESENT,
            similarityScore = 0.842f,
            teacherCode = "FAC101",
            teacherName = "Dr. Sharma",
            subject = "Computer Vision"
        )
    )

    @Test
    fun writeCsvEscapesCommasAndWritesHeaders() {
        val out = ByteArrayOutputStream()
        exporter.writeCsv(sampleRecords, mapOf(10L to sampleSession), out)
        val csv = out.toString(Charsets.UTF_8.name())

        assertTrue(csv.contains("Student Name,USN,Department,Class/Section,Date,Time Marked Present,Session,Teacher Name,Teacher ID,Subject"))
        assertTrue(csv.contains("\"Alice, K.\",1MS22CS001,CSE,5A,2026-12-08"))
        assertTrue(csv.contains("AI Lab Morning,Dr. Sharma,FAC101,Computer Vision,CONFIRMED,PRESENT,0.842"))
    }

    @Test
    fun writeExcelProducesValidZipXlsxHeader() {
        val out = ByteArrayOutputStream()
        exporter.writeExcel(sampleRecords, mapOf(10L to sampleSession), out)
        val bytes = out.toByteArray()

        // XLSX is an OOXML ZIP archive starting with 'PK' (0x50, 0x4B)
        assertTrue(bytes.size > 200)
        assertTrue(bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())
    }
}
