package com.smartattendance.ai.auth

import com.smartattendance.ai.data.repository.StudentSummary
import com.smartattendance.ai.data.repository.TeacherSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LoginRole {
    TEACHER,
    STUDENT
}

sealed class ActiveUser {
    data object LoggedOut : ActiveUser()
    data class TeacherUser(
        val teacher: TeacherSummary,
        val verifiedByFace: Boolean = false
    ) : ActiveUser()

    data class StudentUser(
        val student: StudentSummary,
        val verifiedByFace: Boolean = false
    ) : ActiveUser()

    data object FirstTimeSetup : ActiveUser()
}

class AuthSessionManager {
    private val _activeUser = MutableStateFlow<ActiveUser>(ActiveUser.LoggedOut)
    val activeUser: StateFlow<ActiveUser> = _activeUser.asStateFlow()

    fun loginAsTeacher(teacher: TeacherSummary, verifiedByFace: Boolean = false) {
        _activeUser.value = ActiveUser.TeacherUser(teacher = teacher, verifiedByFace = verifiedByFace)
    }

    fun loginAsStudent(student: StudentSummary, verifiedByFace: Boolean = false) {
        _activeUser.value = ActiveUser.StudentUser(student = student, verifiedByFace = verifiedByFace)
    }

    fun enterFirstTimeSetup() {
        _activeUser.value = ActiveUser.FirstTimeSetup
    }

    fun logout() {
        _activeUser.value = ActiveUser.LoggedOut
    }
}
