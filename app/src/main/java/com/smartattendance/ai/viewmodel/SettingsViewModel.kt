package com.smartattendance.ai.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.data.preferences.AppSettings
import com.smartattendance.ai.ml.EmbeddingMath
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

data class CalibrationMetrics(
    val genuinePairCount: Int,
    val genuineMin: Float?,
    val genuineMean: Float?,
    val impostorPairCount: Int,
    val impostorMax: Float?,
    val impostorMean: Float?,
    val suggestedConfirmedThreshold: Float?,
    val suggestedUncertainThreshold: Float?
)

data class PairwisePhotoComparison(
    val cosineSimilarity: Float,
    val euclideanDistance: Float
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val calibrationMetrics: CalibrationMetrics? = null,
    val pairwiseComparison: PairwisePhotoComparison? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class SettingsViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val transient = MutableStateFlow(SettingsUiState())

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settingsStore.settings,
        transient
    ) { settings, extra ->
        extra.copy(settings = settings)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun clearMessages() {
        transient.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun updateThresholds(confirmed: Float, uncertain: Float, minMargin: Float) {
        container.settingsStore.updateThresholds(confirmed, uncertain, minMargin)
    }

    fun updateRuntimeOptions(
        consistentFrames: Int,
        windowMs: Long,
        frameIntervalMs: Long,
        frontCameraDefault: Boolean
    ) {
        container.settingsStore.updateRecognitionRuntime(
            requiredConsistentFrames = consistentFrames,
            consistencyWindowMs = windowMs,
            frameIntervalMs = frameIntervalMs,
            useFrontCameraByDefault = frontCameraDefault
        )
    }

    fun resetThresholdDefaults() {
        container.settingsStore.resetDefaults()
        transient.update { it.copy(statusMessage = "Reset thresholds to initial defaults.") }
    }

    fun enableAdminPin(pin: String) {
        runCatching {
            container.settingsStore.setAdminPin(pin)
        }.onSuccess {
            transient.update { it.copy(statusMessage = "Admin PIN enabled.") }
        }.onFailure { err ->
            transient.update { it.copy(errorMessage = err.message ?: "Invalid PIN.") }
        }
    }

    fun disableAdminPin() {
        container.settingsStore.disableAdminPin()
        transient.update { it.copy(statusMessage = "Admin PIN lock disabled.") }
    }

    /**
     * Computes empirical genuine (same-student multi-sample) and impostor (different-student)
     * cosine similarity distributions from the encrypted embeddings stored in Room.
     */
    fun analyzeRegisteredDistributions() {
        viewModelScope.launch {
            transient.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val profiles = container.studentRepository.getRegisteredProfiles()
            val genuineScores = mutableListOf<Float>()
            val impostorScores = mutableListOf<Float>()

            for (profile in profiles) {
                val samples = profile.sampleEmbeddings
                for (i in 0 until samples.size) {
                    for (j in i + 1 until samples.size) {
                        genuineScores.add(EmbeddingMath.cosineSimilarity(samples[i], samples[j]))
                    }
                }
            }

            for (i in 0 until profiles.size) {
                for (j in i + 1 until profiles.size) {
                    impostorScores.add(
                        EmbeddingMath.cosineSimilarity(
                            profiles[i].centroidEmbedding,
                            profiles[j].centroidEmbedding
                        )
                    )
                }
            }

            val genuineMin = genuineScores.minOrNull()
            val genuineMean = genuineScores.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val impostorMax = impostorScores.maxOrNull()
            val impostorMean = impostorScores.takeIf { it.isNotEmpty() }?.average()?.toFloat()

            val suggestedConfirmed = if (genuineMin != null && impostorMax != null) {
                ((genuineMin + impostorMax) / 2f + 0.04f).coerceIn(0.50f, 0.90f)
            } else null

            val suggestedUncertain = if (impostorMax != null && suggestedConfirmed != null) {
                ((impostorMax + suggestedConfirmed) / 2f).coerceIn(0.35f, suggestedConfirmed - 0.04f)
            } else null

            transient.update {
                it.copy(
                    isBusy = false,
                    calibrationMetrics = CalibrationMetrics(
                        genuinePairCount = genuineScores.size,
                        genuineMin = genuineMin,
                        genuineMean = genuineMean,
                        impostorPairCount = impostorScores.size,
                        impostorMax = impostorMax,
                        impostorMean = impostorMean,
                        suggestedConfirmedThreshold = suggestedConfirmed,
                        suggestedUncertainThreshold = suggestedUncertain
                    ),
                    statusMessage = if (profiles.isEmpty()) {
                        "Register at least 2 students with multiple photos to compute calibration metrics."
                    } else {
                        "Computed empirical genuine/impostor similarity statistics."
                    }
                )
            }
        }
    }

    fun compareTwoPhotos(uriA: Uri, uriB: Uri) {
        viewModelScope.launch {
            transient.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            try {
                val embA = extractFromUri(uriA)
                val embB = extractFromUri(uriB)
                val sim = EmbeddingMath.cosineSimilarity(embA, embB)
                val dist = EmbeddingMath.euclideanDistance(embA, embB)
                transient.update {
                    it.copy(
                        isBusy = false,
                        pairwiseComparison = PairwisePhotoComparison(sim, dist)
                    )
                }
            } catch (e: Exception) {
                transient.update {
                    it.copy(isBusy = false, errorMessage = e.message ?: "Photo comparison failed.")
                }
            }
        }
    }

    private suspend fun extractFromUri(uri: Uri): FloatArray {
        val bmp = withContext(Dispatchers.IO) {
            com.smartattendance.ai.ml.ImageUtils.decodeBitmapFromUri(appContext, uri)
        } ?: throw IllegalArgumentException("Could not decode image.")
        return when (val v = container.faceDetectorService.detectForRegistration(bmp)) {
            is RegistrationFaceValidation.Rejected -> throw IllegalArgumentException(v.reason)
            is RegistrationFaceValidation.Valid -> container.faceRecognitionEngine.extractEmbedding(v.alignedFaceBitmap)
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            transient.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            runCatching {
                container.backupRepository.exportBackupToUri(uri)
            }.onSuccess { count ->
                transient.update {
                    it.copy(isBusy = false, statusMessage = "Backed up $count student(s) and attendance history.")
                }
            }.onFailure { err ->
                transient.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Backup failed.")
                }
            }
        }
    }

    fun restoreBackup(uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            transient.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            runCatching {
                container.backupRepository.restoreBackupFromUri(uri, replaceExisting)
            }.onSuccess { summary ->
                transient.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Restored ${summary.studentsRestored} students, " +
                            "${summary.embeddingsRestored} embeddings, " +
                            "${summary.sessionsRestored} sessions, ${summary.recordsRestored} records."
                    )
                }
            }.onFailure { err ->
                transient.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Restore failed.")
                }
            }
        }
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(appContext.applicationContext, container) as T
            }
    }
}
