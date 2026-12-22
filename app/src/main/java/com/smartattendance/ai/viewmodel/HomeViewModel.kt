package com.smartattendance.ai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.repository.AttendanceRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val totalStudents: Int = 0,
    val totalTeachers: Int = 0,
    val todayPresentCount: Int = 0,
    val recentSessions: List<AttendanceSessionEntity> = emptyList(),
    val todayDate: String = AttendanceRepository.todayDateKey()
)

class HomeViewModel(
    container: AppContainer
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        container.studentRepository.observeStudentCount(),
        container.teacherRepository.observeTeacherCount(),
        container.attendanceRepository.observeTodayPresentCount(),
        container.attendanceRepository.observeAllSessions()
    ) { studentCount, teacherCount, todayPresent, sessions ->
        HomeUiState(
            totalStudents = studentCount,
            totalTeachers = teacherCount,
            todayPresentCount = todayPresent,
            recentSessions = sessions.take(5)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(container) as T
            }
    }
}
