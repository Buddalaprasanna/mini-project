package com.smartattendance.ai.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HistoryFilter(
    val dateFilter: String = "",
    val studentQuery: String = "",
    val classFilter: String = "",
    val teacherFilter: String = "",
    val sessionIdFilter: Long? = null
)

data class HistoryReportsUiState(
    val filter: HistoryFilter = HistoryFilter(),
    val sessions: List<AttendanceSessionEntity> = emptyList(),
    val availableDates: List<String> = emptyList(),
    val availableClasses: List<String> = emptyList(),
    val availableTeachers: List<String> = emptyList(),
    val filteredRecords: List<AttendanceRecordEntity> = emptyList(),
    val sessionsById: Map<Long, AttendanceSessionEntity> = emptyMap(),
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class HistoryReportsViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val filterFlow = MutableStateFlow(HistoryFilter())
    private val transientState = MutableStateFlow(HistoryReportsUiState())

    val uiState: StateFlow<HistoryReportsUiState> = combine(
        filterFlow,
        container.attendanceRepository.observeAllSessions(),
        container.attendanceRepository.observeAllRecords(),
        transientState
    ) { filter, sessions, allRecords, extra ->
        val sessionsById = sessions.associateBy { it.id }
        val filtered = allRecords.filter { rec ->
            val session = sessionsById[rec.sessionId]
            val recTeacher = rec.teacherName.ifBlank { session?.teacherName.orEmpty() }
            val matchesDate = filter.dateFilter.isBlank() || rec.dateKey == filter.dateFilter
            val matchesClass = filter.classFilter.isBlank() ||
                rec.classSection.equals(filter.classFilter, ignoreCase = true)
            val matchesTeacher = filter.teacherFilter.isBlank() ||
                recTeacher.equals(filter.teacherFilter, ignoreCase = true)
            val matchesSession = filter.sessionIdFilter == null || rec.sessionId == filter.sessionIdFilter
            val q = filter.studentQuery.trim()
            val matchesStudent = q.isEmpty() ||
                rec.studentName.contains(q, ignoreCase = true) ||
                rec.studentUsn.contains(q, ignoreCase = true)
            matchesDate && matchesClass && matchesTeacher && matchesSession && matchesStudent
        }
        val dates = allRecords.map { it.dateKey }.distinct().sortedDescending()
        val classes = allRecords.map { it.classSection }.filter { it.isNotBlank() }.distinct().sorted()
        val teachers = (allRecords.map { it.teacherName } + sessions.map { it.teacherName })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        extra.copy(
            filter = filter,
            sessions = sessions,
            availableDates = dates,
            availableClasses = classes,
            availableTeachers = teachers,
            filteredRecords = filtered,
            sessionsById = sessionsById
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryReportsUiState()
    )

    fun setDateFilter(date: String) {
        filterFlow.update { it.copy(dateFilter = date) }
    }

    fun setStudentQuery(query: String) {
        filterFlow.update { it.copy(studentQuery = query) }
    }

    fun setClassFilter(classSection: String) {
        filterFlow.update { it.copy(classFilter = classSection) }
    }

    fun setTeacherFilter(teacherName: String) {
        filterFlow.update { it.copy(teacherFilter = teacherName) }
    }

    fun setSessionFilter(sessionId: Long?) {
        filterFlow.update { it.copy(sessionIdFilter = sessionId) }
    }

    fun clearFilters() {
        filterFlow.value = HistoryFilter()
    }

    fun clearMessages() {
        transientState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            container.attendanceRepository.deleteSession(sessionId)
            if (filterFlow.value.sessionIdFilter == sessionId) {
                filterFlow.update { it.copy(sessionIdFilter = null) }
            }
            transientState.update { it.copy(statusMessage = "Deleted session and its records.") }
        }
    }

    fun exportToUri(uri: Uri, isExcel: Boolean) {
        val current = uiState.value
        if (current.filteredRecords.isEmpty()) {
            transientState.update { it.copy(errorMessage = "No attendance records match the current filter.") }
            return
        }
        viewModelScope.launch {
            transientState.update { it.copy(isExporting = true, statusMessage = null, errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                        if (isExcel) {
                            container.attendanceExporter.writeExcel(
                                current.filteredRecords,
                                current.sessionsById,
                                stream
                            )
                        } else {
                            container.attendanceExporter.writeCsv(
                                current.filteredRecords,
                                current.sessionsById,
                                stream
                            )
                        }
                    } ?: throw IllegalStateException("Cannot write to selected file")
                }
            }.onSuccess {
                val kind = if (isExcel) "Excel (.xlsx)" else "CSV"
                transientState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Saved $kind report (${current.filteredRecords.size} rows)."
                    )
                }
            }.onFailure { err ->
                transientState.update {
                    it.copy(isExporting = false, errorMessage = err.message ?: "Export failed.")
                }
            }
        }
    }

    fun buildShareIntent(isExcel: Boolean, onReady: (Intent) -> Unit) {
        val current = uiState.value
        if (current.filteredRecords.isEmpty()) {
            transientState.update { it.copy(errorMessage = "No attendance records match the current filter.") }
            return
        }
        viewModelScope.launch {
            transientState.update { it.copy(isExporting = true, statusMessage = null, errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val ext = if (isExcel) "xlsx" else "csv"
                    val mime = if (isExcel) {
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    } else {
                        "text/csv"
                    }
                    val fileName = "attendance_report_${System.currentTimeMillis()}.$ext"
                    container.attendanceExporter.exportToCacheFileAndShareIntent(
                        context = appContext,
                        fileName = fileName,
                        mimeType = mime,
                        records = current.filteredRecords,
                        sessionsById = current.sessionsById,
                        isExcel = isExcel
                    )
                }
            }.onSuccess { (file, intent) ->
                transientState.update {
                    it.copy(isExporting = false, statusMessage = "Prepared ${file.name} for sharing.")
                }
                onReady(intent)
            }.onFailure { err ->
                transientState.update {
                    it.copy(isExporting = false, errorMessage = err.message ?: "Share export failed.")
                }
            }
        }
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HistoryReportsViewModel(appContext.applicationContext, container) as T
            }
    }
}
