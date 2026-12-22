package com.smartattendance.ai.ml

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceLandmark
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object FaceAlignment {

    const val MODEL_INPUT_SIZE = 112

    /**
     * Aligns (using eye landmarks when available so head roll is leveled) and crops a detected face
     * with a slight context margin, then resizes it to 112x112 RGB Bitmap for MobileFaceNet.
     */
    fun extractAlignedFaceBitmap(
        source: Bitmap,
        face: Face,
        targetSize: Int = MODEL_INPUT_SIZE
    ): Bitmap {
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position

        val alignedSource = if (leftEye != null && rightEye != null) {
            rotateAroundCenter(source, face.boundingBox, leftEye, rightEye)
        } else {
            source
        }

        val box = face.boundingBox
        val padX = (box.width() * 0.12f).roundToInt()
        val padY = (box.height() * 0.14f).roundToInt()

        val left = max(0, box.left - padX)
        val top = max(0, box.top - padY)
        val right = min(alignedSource.width, box.right + padX)
        val bottom = min(alignedSource.height, box.bottom + padY)

        val cropW = max(1, right - left)
        val cropH = max(1, bottom - top)

        val cropped = Bitmap.createBitmap(alignedSource, left, top, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)

        if (cropped !== scaled && cropped !== alignedSource) {
            cropped.recycle()
        }
        if (alignedSource !== source) {
            alignedSource.recycle()
        }
        return scaled
    }

    private fun rotateAroundCenter(
        source: Bitmap,
        box: Rect,
        leftEye: PointF,
        rightEye: PointF
    ): Bitmap {
        // ML Kit LEFT_EYE is subject's left eye (on image right in upright front-facing view) or vice versa.
        // Pick horizontal left-to-right vector so angle stays within [-90, 90].
        val (p1, p2) = if (leftEye.x <= rightEye.x) leftEye to rightEye else rightEye to leftEye
        val dy = (p2.y - p1.y).toDouble()
        val dx = (p2.x - p1.x).toDouble()
        if (dx < 1.0) return source
        val angleDeg = Math.toDegrees(atan2(dy, dx)).toFloat()
        if (kotlin.math.abs(angleDeg) < 2.0f) return source

        val matrix = Matrix().apply {
            postRotate(-angleDeg, box.exactCenterX(), box.exactCenterY())
        }
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(source, matrix, null)
        return output
    }
}
