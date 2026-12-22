package com.smartattendance.ai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.auth.ActiveUser
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.repository.StudentSummary
import com.smartattendance.ai.data.repository.TeacherSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class UserProfileUiState(
    val activeUser: ActiveUser = ActiveUser.LoggedOut,
    val studentProfile: StudentSummary? = null,
    val studentRecords: List<AttendanceRecordEntity> = emptyList(),
    val teacherProfile: TeacherSummary? = null,
    val teacherSessions: List<AttendanceSessionEntity> = emptyList(),
    val sessionsById: Map<Long, AttendanceSessionEntity> = emptyMap(),
    val searchFilter: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val searchFilter = MutableStateFlow("")

    private val userRecordsFlow = container.authSessionManager.activeUser.flatMapLatest { user ->
        when (user) {
            is ActiveUser.StudentUser -> container.attendanceRepository.observeRecordsForStudent(user.student.id)
            else -> flowOf(emptyList())
        }
    }

    private val teacherSessionsFlow = container.authSessionManager.activeUser.flatMapLatest { user ->
        when (user) {
            is ActiveUser.TeacherUser -> container.attendanceRepository.observeSessionsForTeacher(user.teacher.teacherCode)
            else -> flowOf(emptyList())
        }
    }

    val uiState: StateFlow<UserProfileUiState> = combine(
        container.authSessionManager.activeUser,
        userRecordsFlow,
        teacherSessionsFlow,
        container.attendanceRepository.observeAllSessions(),
        searchFilter
    ) { user, studentRecords, teacherSessions, allSessions, query ->
        val sessionsMap = allSessions.associateBy { it.id }
        val q = query.trim()

        val filteredStudentRecords = if (q.isEmpty()) {
            studentRecords
        } else {
            studentRecords.filter { rec ->
                val sess = sessionsMap[rec.sessionId]
                val subj = rec.subject.ifBlank { sess?.subject.orEmpty() }
                val tName = rec.teacherName.ifBlank { sess?.teacherName.orEmpty() }
                rec.dateKey.contains(q, ignoreCase = true) ||
                    subj.contains(q, ignoreCase = true) ||
                    tName.contains(q, ignoreCase = true) ||
                    (sess?.title?.contains(q, ignoreCase = true) == true)
            }
        }

        val filteredTeacherSessions = if (q.isEmpty()) {
            teacherSessions
        } else {
            teacherSessions.filter { sess ->
                sess.title.contains(q, ignoreCase = true) ||
                    sess.subject.contains(q, ignoreCase = true) ||
                    sess.dateKey.contains(q, ignoreCase = true) ||
                    sess.classFilter.contains(q, ignoreCase = true)
            }
        }

        UserProfileUiState(
            activeUser = user,
            studentProfile = (user as? ActiveUser.StudentUser)?.student,
            studentRecords = filteredStudentRecords,
            teacherProfile = (user as? ActiveUser.TeacherUser)?.teacher,
            teacherSessions = filteredTeacherSessions,
            sessionsById = sessionsMap,
            searchFilter = query
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserProfileUiState()
    )

    fun updateSearch(query: String) {
        searchFilter.value = query
    }

    fun logout() {
        container.authSessionManager.logout()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProfileViewModel(container) as T
            }
    }
}
