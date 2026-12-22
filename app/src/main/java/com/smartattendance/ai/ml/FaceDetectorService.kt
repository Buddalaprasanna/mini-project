package com.smartattendance.ai.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

sealed class RegistrationFaceValidation {
    data class Valid(
        val face: Face,
        val alignedFaceBitmap: Bitmap,
        val qualityScore: Float
    ) : RegistrationFaceValidation()

    data class Rejected(val reason: String) : RegistrationFaceValidation()
}

class FaceDetectorService {

    private val registrationDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.12f)
            .build()
        FaceDetection.getClient(options)
    }

    private val liveDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.15f)
            .enableTracking()
            .build()
        FaceDetection.getClient(options)
    }

    suspend fun detectForRegistration(bitmap: Bitmap): RegistrationFaceValidation {
        val faces = detectFaces(registrationDetector, InputImage.fromBitmap(bitmap, 0))
        if (faces.isEmpty()) {
            return RegistrationFaceValidation.Rejected("No face detected. Ensure clear lighting and face the camera.")
        }
        if (faces.size > 1) {
            return RegistrationFaceValidation.Rejected("Multiple faces detected (${faces.size}). Registration photos must contain only one student.")
        }
        val face = faces.first()
        val minDim = minOf(face.boundingBox.width(), face.boundingBox.height())
        if (minDim < MIN_REGISTRATION_FACE_PX) {
            return RegistrationFaceValidation.Rejected("Face too small (${minDim}px). Move closer or use a higher-resolution photo.")
        }
        if (abs(face.headEulerAngleY) > MAX_YAW_DEGREES) {
            return RegistrationFaceValidation.Rejected("Head turned too far sideways (${face.headEulerAngleY.toInt()}°). Face forward.")
        }
        if (abs(face.headEulerAngleZ) > MAX_ROLL_DEGREES) {
            return RegistrationFaceValidation.Rejected("Head tilted too much (${face.headEulerAngleZ.toInt()}°). Keep head upright.")
        }

        val aligned = FaceAlignment.extractAlignedFaceBitmap(bitmap, face)
        val sizeFactor = (minDim / 220f).coerceIn(0.4f, 1.0f)
        val poseFactor = (1f - (abs(face.headEulerAngleY) / 45f)).coerceIn(0.4f, 1.0f)
        val quality = (0.5f * sizeFactor + 0.5f * poseFactor).coerceIn(0f, 1f)
        return RegistrationFaceValidation.Valid(face, aligned, quality)
    }

    suspend fun detectForLiveFrame(inputImage: InputImage): List<Face> {
        return detectFaces(liveDetector, inputImage)
    }

    suspend fun detectLargestFace(bitmap: Bitmap): Face? {
        val faces = detectFaces(registrationDetector, InputImage.fromBitmap(bitmap, 0))
        return faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
    }

    private suspend fun detectFaces(detector: FaceDetector, image: InputImage): List<Face> =
        suspendCancellableCoroutine { cont ->
            detector.process(image)
                .addOnSuccessListener { faces ->
                    if (cont.isActive) cont.resume(faces)
                }
                .addOnFailureListener { exc ->
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }

    fun close() {
        runCatching { registrationDetector.close() }
        runCatching { liveDetector.close() }
    }

    companion object {
        private const val MIN_REGISTRATION_FACE_PX = 72
        private const val MAX_YAW_DEGREES = 32f
        private const val MAX_ROLL_DEGREES = 28f
    }
}
