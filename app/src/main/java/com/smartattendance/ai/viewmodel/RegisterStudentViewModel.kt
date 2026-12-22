package com.smartattendance.ai.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.repository.DuplicateUsnException
import com.smartattendance.ai.data.repository.FaceSampleInput
import com.smartattendance.ai.ml.ImageUtils
import com.smartattendance.ai.ml.RegistrationFaceValidation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class CandidateFacePhoto(
    val id: String = UUID.randomUUID().toString(),
    val previewBitmap: Bitmap,
    val isValid: Boolean,
    val statusMessage: String,
    val qualityScore: Float = 0f,
    val embedding: FloatArray? = null
)

data class RegisterStudentUiState(
    val name: String = "",
    val usn: String = "",
    val department: String = "",
    val classSection: String = "",
    val consentChecked: Boolean = false,
    val photos: List<CandidateFacePhoto> = emptyList(),
    val isProcessingPhotos: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val validSampleCount: Int get() = photos.count { it.isValid && it.embedding != null }
}

class RegisterStudentViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterStudentUiState())
    val uiState: StateFlow<RegisterStudentUiState> = _uiState.asStateFlow()

    fun updateName(value: String) = _uiState.update { it.copy(name = value, errorMessage = null, successMessage = null) }
    fun updateUsn(value: String) = _uiState.update { it.copy(usn = value, errorMessage = null, successMessage = null) }
    fun updateDepartment(value: String) = _uiState.update { it.copy(department = value, errorMessage = null, successMessage = null) }
    fun updateClassSection(value: String) = _uiState.update { it.copy(classSection = value, errorMessage = null, successMessage = null) }
    fun setConsent(checked: Boolean) = _uiState.update { it.copy(consentChecked = checked, errorMessage = null) }

    fun clearMessages() = _uiState.update { it.copy(errorMessage = null, successMessage = null) }

    fun addPhotoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhotos = true, errorMessage = null, successMessage = null) }
            val processed = mutableListOf<CandidateFacePhoto>()
            for (uri in uris) {
                val bitmap = withContext(Dispatchers.IO) {
                    ImageUtils.decodeBitmapFromUri(appContext, uri)
                }
                if (bitmap == null) {
                    continue
                }
                processed.add(validateAndExtract(bitmap))
            }
            _uiState.update { state ->
                state.copy(
                    photos = state.photos + processed,
                    isProcessingPhotos = false,
                    errorMessage = if (processed.isEmpty()) "Could not decode selected image(s)." else null
                )
            }
        }
    }

    fun addCapturedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhotos = true, errorMessage = null, successMessage = null) }
            val result = validateAndExtract(bitmap)
            _uiState.update { state ->
                state.copy(
                    photos = state.photos + result,
                    isProcessingPhotos = false
                )
            }
        }
    }

    fun removePhoto(id: String) {
        _uiState.update { state ->
            state.copy(photos = state.photos.filterNot { it.id == id })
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
                            statusMessage = "Embedding extraction failed: ${err.message ?: "model error"}"
                        )
                    }
                )
            }
        }
    }

    fun registerStudent() {
        val current = _uiState.value
        val validSamples = current.photos.mapNotNull { photo ->
            if (photo.isValid && photo.embedding != null) {
                FaceSampleInput(photo.embedding, photo.qualityScore)
            } else {
                null
            }
        }

        when {
            current.name.trim().isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Please enter the student's full name.") }
                return
            }
            current.usn.trim().isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Please enter a unique USN / Student ID.") }
                return
            }
            current.department.trim().isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Please enter the department.") }
                return
            }
            current.classSection.trim().isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Please enter the class / section.") }
                return
            }
            !current.consentChecked -> {
                _uiState.update { it.copy(errorMessage = "Please confirm student facial data consent before registering.") }
                return
            }
            validSamples.isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Add at least 1 valid face photo (2-3 recommended for best accuracy).") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            try {
                if (container.studentRepository.isUsnRegistered(current.usn)) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "Student ID '${current.usn.trim().uppercase()}' is already registered."
                        )
                    }
                    return@launch
                }

                val bestPhoto = current.photos
                    .filter { it.isValid && it.embedding != null }
                    .maxByOrNull { it.qualityScore }
                val thumbPath = bestPhoto?.let {
                    withContext(Dispatchers.IO) {
                        ImageUtils.saveStudentThumbnail(appContext, current.usn.trim().uppercase(), it.previewBitmap)
                    }
                }

                container.studentRepository.registerStudent(
                    usn = current.usn,
                    name = current.name,
                    department = current.department,
                    classSection = current.classSection,
                    thumbnailPath = thumbPath,
                    samples = validSamples,
                    consentGiven = current.consentChecked
                )
                container.settingsStore.setConsentAccepted(true)

                _uiState.value = RegisterStudentUiState(
                    consentChecked = true,
                    successMessage = "Registered ${current.name.trim()} (${current.usn.trim().uppercase()}) with ${validSamples.size} face embedding(s)."
                )
            } catch (dup: DuplicateUsnException) {
                _uiState.update { it.copy(isSaving = false, errorMessage = dup.message) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "Failed to register student.")
                }
            }
        }
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RegisterStudentViewModel(appContext.applicationContext, container) as T
            }
    }
}
