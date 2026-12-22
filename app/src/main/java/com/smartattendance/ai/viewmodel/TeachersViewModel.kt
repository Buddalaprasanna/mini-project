package com.smartattendance.ai.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.repository.DuplicateTeacherCodeException
import com.smartattendance.ai.data.repository.FaceSampleInput
import com.smartattendance.ai.data.repository.TeacherSummary
import com.smartattendance.ai.ml.ImageUtils
import com.smartattendance.ai.ml.MatchThresholdConfig
import com.smartattendance.ai.ml.MatchTier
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
import java.util.Locale

data class TeachersUiState(
    val searchQuery: String = "",
    val teachers: List<TeacherSummary> = emptyList(),
    val formName: String = "",
    val formTeacherCode: String = "",
    val formDepartment: String = "",
    val formDesignation: String = "Assistant Professor",
    val formSubjects: String = "",
    val formConsentChecked: Boolean = false,
    val formPhotos: List<CandidateFacePhoto> = emptyList(),
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val validFormSamples: Int get() = formPhotos.count { it.isValid && it.embedding != null }
}

class TeachersViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val formAndTransient = MutableStateFlow(TeachersUiState())

    val uiState: StateFlow<TeachersUiState> = combine(
        searchQuery,
        container.teacherRepository.observeTeacherSummaries(),
        formAndTransient
    ) { query, allTeachers, extra ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allTeachers
        } else {
            allTeachers.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.teacherCode.contains(trimmed, ignoreCase = true) ||
                    it.department.contains(trimmed, ignoreCase = true) ||
                    it.subjects.contains(trimmed, ignoreCase = true)
            }
        }
        extra.copy(searchQuery = query, teachers = filtered)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TeachersUiState()
    )

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun updateFormName(v: String) = formAndTransient.update { it.copy(formName = v, errorMessage = null, statusMessage = null) }
    fun updateFormCode(v: String) = formAndTransient.update { it.copy(formTeacherCode = v, errorMessage = null, statusMessage = null) }
    fun updateFormDepartment(v: String) = formAndTransient.update { it.copy(formDepartment = v, errorMessage = null, statusMessage = null) }
    fun updateFormDesignation(v: String) = formAndTransient.update { it.copy(formDesignation = v, errorMessage = null, statusMessage = null) }
    fun updateFormSubjects(v: String) = formAndTransient.update { it.copy(formSubjects = v, errorMessage = null, statusMessage = null) }
    fun setFormConsent(v: Boolean) = formAndTransient.update { it.copy(formConsentChecked = v, errorMessage = null) }

    fun clearMessages() {
        formAndTransient.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun addFormPhotoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            val processed = mutableListOf<CandidateFacePhoto>()
            for (uri in uris) {
                val bmp = withContext(Dispatchers.IO) { ImageUtils.decodeBitmapFromUri(appContext, uri) }
                    ?: continue
                processed.add(validateAndExtract(bmp))
            }
            formAndTransient.update { state ->
                state.copy(
                    formPhotos = state.formPhotos + processed,
                    isProcessing = false
                )
            }
        }
    }

    fun addFormCapturedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            val item = validateAndExtract(bitmap)
            formAndTransient.update { state ->
                state.copy(
                    formPhotos = state.formPhotos + item,
                    isProcessing = false
                )
            }
        }
    }

    fun removeFormPhoto(id: String) {
        formAndTransient.update { state ->
            state.copy(formPhotos = state.formPhotos.filterNot { it.id == id })
        }
    }

    fun registerTeacher() {
        val current = formAndTransient.value
        val validSamples = current.formPhotos.mapNotNull { photo ->
            if (photo.isValid && photo.embedding != null) {
                FaceSampleInput(photo.embedding, photo.qualityScore)
            } else {
                null
            }
        }

        when {
            current.formName.trim().isEmpty() -> {
                formAndTransient.update { it.copy(errorMessage = "Please enter the teacher's full name.") }
                return
            }
            current.formTeacherCode.trim().isEmpty() -> {
                formAndTransient.update { it.copy(errorMessage = "Please enter a unique Faculty / Teacher ID.") }
                return
            }
            current.formDepartment.trim().isEmpty() -> {
                formAndTransient.update { it.copy(errorMessage = "Please enter the department.") }
                return
            }
            current.formDesignation.trim().isEmpty() -> {
                formAndTransient.update { it.copy(errorMessage = "Please enter the designation.") }
                return
            }
            validSamples.isNotEmpty() && !current.formConsentChecked -> {
                formAndTransient.update { it.copy(errorMessage = "Please confirm consent before saving facial embeddings.") }
                return
            }
        }

        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, errorMessage = null, statusMessage = null) }
            try {
                val bestPhoto = current.formPhotos
                    .filter { it.isValid && it.embedding != null }
                    .maxByOrNull { it.qualityScore }
                val thumbPath = bestPhoto?.let {
                    withContext(Dispatchers.IO) {
                        ImageUtils.saveStudentThumbnail(
                            appContext,
                            "TEACHER_${current.formTeacherCode.trim().uppercase()}",
                            it.previewBitmap
                        )
                    }
                }

                container.teacherRepository.registerTeacher(
                    teacherCode = current.formTeacherCode,
                    name = current.formName,
                    department = current.formDepartment,
                    designation = current.formDesignation,
                    subjects = current.formSubjects,
                    thumbnailPath = thumbPath,
                    samples = validSamples,
                    consentGiven = current.formConsentChecked || validSamples.isEmpty()
                )

                formAndTransient.update {
                    TeachersUiState(
                        formDesignation = "Assistant Professor",
                        formConsentChecked = it.formConsentChecked,
                        statusMessage = "Registered Teacher ${current.formName.trim()} (${current.formTeacherCode.trim().uppercase()})."
                    )
                }
            } catch (dup: DuplicateTeacherCodeException) {
                formAndTransient.update { it.copy(isProcessing = false, errorMessage = dup.message) }
            } catch (e: Exception) {
                formAndTransient.update {
                    it.copy(isProcessing = false, errorMessage = e.message ?: "Failed to register teacher.")
                }
            }
        }
    }

    fun updateTeacher(
        teacherId: Long,
        teacherCode: String,
        name: String,
        department: String,
        designation: String,
        subjects: String
    ) {
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, statusMessage = null, errorMessage = null) }
            try {
                container.teacherRepository.updateTeacherDetails(
                    teacherId = teacherId,
                    teacherCode = teacherCode,
                    name = name,
                    department = department,
                    designation = designation,
                    subjects = subjects
                )
                formAndTransient.update {
                    it.copy(isProcessing = false, statusMessage = "Updated teacher profile.")
                }
            } catch (e: Exception) {
                formAndTransient.update {
                    it.copy(isProcessing = false, errorMessage = e.message ?: "Update failed.")
                }
            }
        }
    }

    fun addCapturedPhotoToTeacher(teacherId: Long, teacherCode: String, bitmap: Bitmap) {
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, statusMessage = null, errorMessage = null) }
            when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
                is RegistrationFaceValidation.Rejected -> {
                    formAndTransient.update { it.copy(isProcessing = false, errorMessage = validation.reason) }
                }
                is RegistrationFaceValidation.Valid -> {
                    val emb = runCatching {
                        container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                    }.getOrNull()
                    if (emb == null) {
                        formAndTransient.update {
                            it.copy(isProcessing = false, errorMessage = "Failed to extract facial embedding.")
                        }
                        return@launch
                    }
                    val thumb = withContext(Dispatchers.IO) {
                        ImageUtils.saveStudentThumbnail(
                            appContext,
                            "TEACHER_${teacherCode.trim().uppercase()}",
                            validation.alignedFaceBitmap
                        )
                    }
                    container.teacherRepository.addFaceSamples(
                        teacherId = teacherId,
                        samples = listOf(FaceSampleInput(emb, validation.qualityScore)),
                        newThumbnailPath = thumb
                    )
                    formAndTransient.update {
                        it.copy(isProcessing = false, statusMessage = "Added face sample to teacher profile.")
                    }
                }
            }
        }
    }

    fun verifyTeacherByBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, statusMessage = null, errorMessage = null) }
            val profiles = container.teacherRepository.getTeacherRecognitionProfiles()
            if (profiles.isEmpty()) {
                formAndTransient.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "No teachers have registered face photos yet."
                    )
                }
                return@launch
            }
            when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
                is RegistrationFaceValidation.Rejected -> {
                    formAndTransient.update { it.copy(isProcessing = false, errorMessage = validation.reason) }
                }
                is RegistrationFaceValidation.Valid -> {
                    val emb = runCatching {
                        container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                    }.getOrNull()
                    if (emb == null) {
                        formAndTransient.update {
                            it.copy(isProcessing = false, errorMessage = "Model inference failed.")
                        }
                        return@launch
                    }
                    val settings = container.settingsStore.settings.value
                    val match = container.faceMatcher.match(
                        queryEmbedding = emb,
                        profiles = profiles,
                        config = MatchThresholdConfig(
                            confirmedThreshold = settings.confirmedThreshold,
                            uncertainThreshold = settings.uncertainThreshold,
                            minMargin = settings.minConfidenceMargin
                        )
                    )
                    val simStr = String.format(Locale.US, "%.2f", match.similarity)
                    when (match.tier) {
                        MatchTier.CONFIRMED -> formAndTransient.update {
                            it.copy(
                                isProcessing = false,
                                statusMessage = "Verified Faculty: ${match.student?.name} (${match.student?.usn}) • Similarity $simStr"
                            )
                        }
                        MatchTier.UNCERTAIN -> formAndTransient.update {
                            it.copy(
                                isProcessing = false,
                                statusMessage = "Uncertain Faculty Match: ${match.student?.name} (${match.student?.usn}) • Similarity $simStr"
                            )
                        }
                        MatchTier.UNKNOWN -> formAndTransient.update {
                            it.copy(
                                isProcessing = false,
                                errorMessage = "Teacher face not recognized (best similarity $simStr)."
                            )
                        }
                    }
                }
            }
        }
    }

    fun deleteTeacher(teacherId: Long) {
        viewModelScope.launch {
            formAndTransient.update { it.copy(isProcessing = true, statusMessage = null, errorMessage = null) }
            container.teacherRepository.deleteTeacher(teacherId)
            formAndTransient.update {
                it.copy(isProcessing = false, statusMessage = "Deleted teacher profile.")
            }
        }
    }

    private suspend fun validateAndExtract(bitmap: Bitmap): CandidateFacePhoto {
        return when (val validation = container.faceDetectorService.detectForRegistration(bitmap)) {
            is RegistrationFaceValidation.Rejected -> {
                CandidateFacePhoto(
                    previewBitmap = bitmap,
                    isValid = false,
                    statusMessage = validation.reason
                )
            }
            is RegistrationFaceValidation.Valid -> {
                val embeddingResult = runCatching {
                    container.faceRecognitionEngine.extractEmbedding(validation.alignedFaceBitmap)
                }
                embeddingResult.fold(
                    onSuccess = { embedding ->
                        CandidateFacePhoto(
                            previewBitmap = validation.alignedFaceBitmap,
                            isValid = true,
                            statusMessage = "Valid face (${(validation.qualityScore * 100).toInt()}% quality)",
                            qualityScore = validation.qualityScore,
                            embedding = embedding
                        )
                    },
                    onFailure = { err ->
                        CandidateFacePhoto(
                            previewBitmap = bitmap,
                            isValid = false,
                            statusMessage = "Embedding failed: ${err.message ?: "error"}"
                        )
                    }
                )
            }
        }
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TeachersViewModel(appContext.applicationContext, container) as T
            }
    }
}
