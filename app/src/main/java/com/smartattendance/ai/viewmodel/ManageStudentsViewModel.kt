package com.smartattendance.ai.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.repository.FaceSampleInput
import com.smartattendance.ai.data.repository.StudentSummary
import com.smartattendance.ai.ml.ImageUtils
import com.smartattendance.ai.ml.RegistrationFaceValidation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ManageStudentsUiState(
    val searchQuery: String = "",
    val students: List<StudentSummary> = emptyList(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ManageStudentsViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val transientState = MutableStateFlow(ManageStudentsUiState())

    val uiState: StateFlow<ManageStudentsUiState> = combine(
        searchQuery,
        container.studentRepository.observeStudentSummaries(),
        transientState
    ) { query, allStudents, extra ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allStudents
        } else {
            allStudents.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.usn.contains(trimmed, ignoreCase = true) ||
                    it.department.contains(trimmed, ignoreCase = true) ||
                    it.classSection.contains(trimmed, ignoreCase = true)
            }
        }
        extra.copy(
            searchQuery = query,
            students = filtered
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ManageStudentsUiState()
    )

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun clearFeedback() {
        transientState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun updateStudent(
        studentId: Long,
        usn: String,
        name: String,
        department: String,
        classSection: String
    ) {
        viewModelScope.launch {
            transientState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            try {
                container.studentRepository.updateStudentDetails(
                    studentId = studentId,
                    usn = usn,
                    name = name,
                    department = department,
                    classSection = classSection
                )
                transientState.update {
                    it.copy(isBusy = false, statusMessage = "Updated student details.")
                }
            } catch (e: Exception) {
                transientState.update {
                    it.copy(isBusy = false, errorMessage = e.message ?: "Failed to update student.")
                }
            }
        }
    }

    fun addPhotosToStudent(studentId: Long, usn: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            transientState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val validSamples = mutableListOf<FaceSampleInput>()
            var bestThumb: Bitmap? = null
            var bestScore = -1f
            var rejectedCount = 0

            for (uri in uris) {
                val bitmap = withContext(Dispatchers.IO) {
                    ImageUtils.decodeBitmapFromUri(appContext, uri)
                } ?: continue
                when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
                    is RegistrationFaceValidation.Valid -> {
                        val emb = runCatching {
                            container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                        }.getOrNull()
                        if (emb != null) {
                            validSamples.add(FaceSampleInput(emb, validation.qualityScore))
                            if (validation.qualityScore > bestScore) {
                                bestScore = validation.qualityScore
                                bestThumb = validation.alignedFaceBitmap
                            }
                        } else {
                            rejectedCount++
                        }
                    }
                    is RegistrationFaceValidation.Rejected -> rejectedCount++
                }
            }

            if (validSamples.isEmpty()) {
                transientState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = "No usable faces found in selected image(s) ($rejectedCount rejected)."
                    )
                }
                return@launch
            }

            val thumbPath = bestThumb?.let {
                withContext(Dispatchers.IO) { ImageUtils.saveStudentThumbnail(appContext, usn, it) }
            }
            container.studentRepository.addFaceSamples(studentId, validSamples, thumbPath)
            transientState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Added ${validSamples.size} face sample(s)" +
                        if (rejectedCount > 0) " ($rejectedCount rejected)." else "."
                )
            }
        }
    }

    fun addCapturedPhotoToStudent(studentId: Long, usn: String, bitmap: Bitmap) {
        viewModelScope.launch {
            transientState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
                is RegistrationFaceValidation.Rejected -> {
                    transientState.update { it.copy(isBusy = false, errorMessage = validation.reason) }
                }
                is RegistrationFaceValidation.Valid -> {
                    val emb = runCatching {
                        container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                    }.getOrNull()
                    if (emb == null) {
                        transientState.update {
                            it.copy(isBusy = false, errorMessage = "Failed to compute facial embedding.")
                        }
                        return@launch
                    }
                    val thumbPath = withContext(Dispatchers.IO) {
                        ImageUtils.saveStudentThumbnail(appContext, usn, validation.alignedFaceBitmap)
                    }
                    container.studentRepository.addFaceSamples(
                        studentId,
                        listOf(FaceSampleInput(emb, validation.qualityScore)),
                        thumbPath
                    )
                    transientState.update {
                        it.copy(isBusy = false, statusMessage = "Added new camera face sample.")
                    }
                }
            }
        }
    }

    fun deleteStudent(studentId: Long) {
        viewModelScope.launch {
            transientState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            container.studentRepository.deleteStudent(studentId)
            transientState.update {
                it.copy(isBusy = false, statusMessage = "Deleted student and facial embeddings.")
            }
        }
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ManageStudentsViewModel(appContext.applicationContext, container) as T
            }
    }
}
