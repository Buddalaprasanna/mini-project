package com.smartattendance.ai.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import org.dhatim.fastexcel.Workbook
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class AttendanceExporter {

    fun writeCsv(
        records: List<AttendanceRecordEntity>,
        sessionsById: Map<Long, AttendanceSessionEntity>,
        outputStream: OutputStream
    ) {
        val writer = outputStream.bufferedWriter(Charsets.UTF_8)
        writer.appendLine("Student Name,USN,Department,Class/Section,Date,Time Marked Present,Session,Teacher Name,Teacher ID,Subject,Recognition Status,Attendance Status,Similarity")
        for (record in records) {
            val session = sessionsById[record.sessionId]
            val sessionTitle = session?.title ?: "Session #${record.sessionId}"
            val teacherName = record.teacherName.ifBlank { session?.teacherName.orEmpty() }
            val teacherCode = record.teacherCode.ifBlank { session?.teacherCode.orEmpty() }
            val subject = record.subject.ifBlank { session?.subject.orEmpty() }
            val formattedTime = formatTime(record.markedAt)
            val simText = String.format(Locale.US, "%.3f", record.similarityScore)
            val row = listOf(
                escapeCsv(record.studentName),
                escapeCsv(record.studentUsn),
                escapeCsv(record.department),
                escapeCsv(record.classSection),
                escapeCsv(record.dateKey),
                escapeCsv(formattedTime),
                escapeCsv(sessionTitle),
                escapeCsv(teacherName),
                escapeCsv(teacherCode),
                escapeCsv(subject),
                escapeCsv(record.recognitionStatus.name),
                escapeCsv(record.attendanceStatus.name),
                simText
            ).joinToString(",")
            writer.appendLine(row)
        }
        writer.flush()
    }

    fun writeExcel(
        records: List<AttendanceRecordEntity>,
        sessionsById: Map<Long, AttendanceSessionEntity>,
        outputStream: OutputStream
    ) {
        val workbook = Workbook(outputStream, "SmartAttendanceAI", "1.0")
        val sheet = workbook.newWorksheet("Attendance")

        val headers = listOf(
            "Student Name",
            "USN",
            "Department",
            "Class/Section",
            "Date",
            "Time Marked Present",
            "Session",
            "Teacher Name",
            "Teacher ID",
            "Subject",
            "Recognition Status",
            "Attendance Status",
            "Similarity"
        )
        headers.forEachIndexed { col, title ->
            sheet.value(0, col, title)
            sheet.style(0, col).bold().set()
        }

        records.forEachIndexed { idx, record ->
            val row = idx + 1
            val session = sessionsById[record.sessionId]
            val sessionTitle = session?.title ?: "Session #${record.sessionId}"
            val teacherName = record.teacherName.ifBlank { session?.teacherName.orEmpty() }
            val teacherCode = record.teacherCode.ifBlank { session?.teacherCode.orEmpty() }
            val subject = record.subject.ifBlank { session?.subject.orEmpty() }
            sheet.value(row, 0, record.studentName)
            sheet.value(row, 1, record.studentUsn)
            sheet.value(row, 2, record.department)
            sheet.value(row, 3, record.classSection)
            sheet.value(row, 4, record.dateKey)
            sheet.value(row, 5, formatTime(record.markedAt))
            sheet.value(row, 6, sessionTitle)
            sheet.value(row, 7, teacherName)
            sheet.value(row, 8, teacherCode)
            sheet.value(row, 9, subject)
            sheet.value(row, 10, record.recognitionStatus.name)
            sheet.value(row, 11, record.attendanceStatus.name)
            sheet.value(row, 12, record.similarityScore.toDouble())
        }

        workbook.finish()
    }

    fun exportToCacheFileAndShareIntent(
        context: Context,
        fileName: String,
        mimeType: String,
        records: List<AttendanceRecordEntity>,
        sessionsById: Map<Long, AttendanceSessionEntity>,
        isExcel: Boolean
    ): Pair<File, Intent> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, fileName)
        FileOutputStream(file).use { out ->
            if (isExcel) {
                writeExcel(records, sessionsById, out)
            } else {
                writeCsv(records, sessionsById, out)
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Smart Attendance Report - $fileName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return file to shareIntent
    }

    companion object {
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.US)

        fun formatTime(epochMillis: Long): String =
            Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
                .format(TIME_FORMATTER)

        fun escapeCsv(value: String): String {
            val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
            if (!needsQuotes) return value
            return "\"${value.replace("\"", "\"\"")}\""
        }
    }
}
