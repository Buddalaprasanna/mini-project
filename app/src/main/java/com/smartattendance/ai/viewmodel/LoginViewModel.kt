package com.smartattendance.ai.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.auth.LoginRole
import com.smartattendance.ai.ml.MatchThresholdConfig
import com.smartattendance.ai.ml.MatchTier
import com.smartattendance.ai.ml.RegistrationFaceValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class LoginUiState(
    val selectedRole: LoginRole = LoginRole.TEACHER,
    val idInput: String = "",
    val adminPinInput: String = "",
    val isAdminPinRequired: Boolean = false,
    val registeredTeacherCount: Int = 0,
    val registeredStudentCount: Int = 0,
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

class LoginViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val localState = MutableStateFlow(LoginUiState())

    val uiState: StateFlow<LoginUiState> = combine(
        localState,
        container.teacherRepository.observeTeacherCount(),
        container.studentRepository.observeStudentCount(),
        container.settingsStore.settings
    ) { state, teacherCount, studentCount, settings ->
        state.copy(
            registeredTeacherCount = teacherCount,
            registeredStudentCount = studentCount,
            isAdminPinRequired = settings.adminPinEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LoginUiState()
    )

    fun selectRole(role: LoginRole) {
        localState.update { it.copy(selectedRole = role, errorMessage = null, idInput = "", adminPinInput = "") }
    }

    fun updateIdInput(value: String) {
        localState.update { it.copy(idInput = value, errorMessage = null) }
    }

    fun updateAdminPinInput(value: String) {
        localState.update { it.copy(adminPinInput = value.filter(Char::isDigit).take(8), errorMessage = null) }
    }

    fun clearError() {
        localState.update { it.copy(errorMessage = null) }
    }

    fun loginWithId() {
        val current = uiState.value
        val code = current.idInput.trim()
        if (code.isEmpty()) {
            val label = if (current.selectedRole == LoginRole.TEACHER) "Faculty / Teacher ID" else "Student USN / ID"
            localState.update { it.copy(errorMessage = "Please enter your $label.") }
            return
        }

        viewModelScope.launch {
            localState.update { it.copy(isBusy = true, errorMessage = null) }
            when (current.selectedRole) {
                LoginRole.TEACHER -> {
                    if (current.isAdminPinRequired && !container.settingsStore.verifyAdminPin(current.adminPinInput)) {
                        localState.update { it.copy(isBusy = false, errorMessage = "Invalid Admin PIN.") }
                        return@launch
                    }
                    val teacher = container.teacherRepository.getTeacherSummaryByCode(code)
                    if (teacher == null) {
                        localState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = "No teacher found with Faculty ID '${code.uppercase()}'. Use First-Time Setup to register."
                            )
                        }
                    } else {
                        localState.update { it.copy(isBusy = false) }
                        container.authSessionManager.loginAsTeacher(teacher, verifiedByFace = false)
                    }
                }
                LoginRole.STUDENT -> {
                    val student = container.studentRepository.getStudentSummaryByUsn(code)
                    if (student == null) {
                        localState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = "No student found with USN '${code.uppercase()}'. Ask your teacher or register first."
                            )
                        }
                    } else {
                        localState.update { it.copy(isBusy = false) }
                        container.authSessionManager.loginAsStudent(student, verifiedByFace = false)
                    }
                }
            }
        }
    }

    fun loginWithFaceBitmap(bitmap: Bitmap) {
        val role = uiState.value.selectedRole
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true, errorMessage = null) }
            val profiles = when (role) {
                LoginRole.TEACHER -> container.teacherRepository.getTeacherRecognitionProfiles()
                LoginRole.STUDENT -> container.studentRepository.getRegisteredProfiles()
            }
            if (profiles.isEmpty()) {
                val roleLabel = if (role == LoginRole.TEACHER) "teachers" else "students"
                localState.update {
                    it.copy(isBusy = false, errorMessage = "No $roleLabel have registered face photos yet.")
                }
                return@launch
            }

            when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
                is RegistrationFaceValidation.Rejected -> {
                    localState.update { it.copy(isBusy = false, errorMessage = validation.reason) }
                }
                is RegistrationFaceValidation.Valid -> {
                    val embedding = runCatching {
                        container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                    }.getOrNull()
                    if (embedding == null) {
                        localState.update {
                            it.copy(isBusy = false, errorMessage = "Face recognition model error.")
                        }
                        return@launch
                    }

                    val settings = container.settingsStore.settings.value
                    val match = container.faceMatcher.match(
                        queryEmbedding = embedding,
                        profiles = profiles,
                        config = MatchThresholdConfig(
                            confirmedThreshold = settings.confirmedThreshold,
                            uncertainThreshold = settings.uncertainThreshold,
                            minMargin = settings.minConfidenceMargin
                        )
                    )
                    if (match.tier == MatchTier.CONFIRMED && match.student != null) {
                        val matchedId = match.student.studentId
                        when (role) {
                            LoginRole.TEACHER -> {
                                val teacher = container.teacherRepository.getTeacherSummaryById(matchedId)
                                if (teacher != null) {
                                    localState.update { it.copy(isBusy = false) }
                                    container.authSessionManager.loginAsTeacher(teacher, verifiedByFace = true)
                                } else {
                                    localState.update { it.copy(isBusy = false, errorMessage = "Teacher profile not found.") }
                                }
                            }
                            LoginRole.STUDENT -> {
                                val student = container.studentRepository.getStudentSummaryById(matchedId)
                                if (student != null) {
                                    localState.update { it.copy(isBusy = false) }
                                    container.authSessionManager.loginAsStudent(student, verifiedByFace = true)
                                } else {
                                    localState.update { it.copy(isBusy = false, errorMessage = "Student profile not found.") }
                                }
                            }
                        }
                    } else {
                        val sim = String.format(Locale.US, "%.2f", match.similarity)
                        localState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = "Face login could not confirm your identity (similarity $sim). Try better lighting or log in with ID."
                            )
                        }
                    }
                }
            }
        }
    }

    fun enterFirstTimeSetup() {
        container.authSessionManager.enterFirstTimeSetup()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LoginViewModel(container) as T
            }
    }
}
