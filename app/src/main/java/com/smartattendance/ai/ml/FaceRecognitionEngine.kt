package com.smartattendance.ai.ml

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/**
 * On-device face recognition embedding extractor backed by MobileFaceNet (.tflite) via Google AI Edge LiteRT.
 *
 * Model contract (verified against assets/mobilefacenet.tflite):
 * - Input tensor: [1, 112, 112, 3] RGB float32, normalized via (channel - 128f) / 128f
 * - Output tensor: [1, 192] float32 embedding, L2-normalized before storage and cosine comparison
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FaceRecognitionEngine(private val context: Context) {

    private val inferenceDispatcher = Dispatchers.Default.limitedParallelism(1)
    private var compiledModel: CompiledModel? = null
    private val pixelBuffer = IntArray(INPUT_SIZE * INPUT_SIZE)
    private val floatInput = FloatArray(INPUT_SIZE * INPUT_SIZE * CHANNELS)

    suspend fun ensureInitialized() = withContext(inferenceDispatcher) {
        if (compiledModel != null) return@withContext
        compiledModel = CompiledModel.create(
            context.assets,
            MODEL_ASSET_NAME,
            CompiledModel.Options(Accelerator.CPU)
        )
    }

    /**
     * Extracts an L2-normalized facial embedding from an aligned 112x112 face bitmap.
     * If the supplied bitmap is not already 112x112, it is scaled defensively.
     */
    suspend fun extractEmbedding(alignedFaceBitmap: Bitmap): FloatArray = withContext(inferenceDispatcher) {
        ensureInitialized()
        val model = checkNotNull(compiledModel) { "MobileFaceNet model failed to initialize" }

        val prepared = if (alignedFaceBitmap.width == INPUT_SIZE && alignedFaceBitmap.height == INPUT_SIZE) {
            alignedFaceBitmap
        } else {
            Bitmap.createScaledBitmap(alignedFaceBitmap, INPUT_SIZE, INPUT_SIZE, true)
        }

        prepared.getPixels(pixelBuffer, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (prepared !== alignedFaceBitmap) {
            prepared.recycle()
        }

        var idx = 0
        for (pixel in pixelBuffer) {
            val r = ((pixel shr 16) and 0xFF)
            val g = ((pixel shr 8) and 0xFF)
            val b = (pixel and 0xFF)
            floatInput[idx++] = (r - IMAGE_MEAN) / IMAGE_STD
            floatInput[idx++] = (g - IMAGE_MEAN) / IMAGE_STD
            floatInput[idx++] = (b - IMAGE_MEAN) / IMAGE_STD
        }

        val inputBuffers = model.createInputBuffers()
        val outputBuffers = model.createOutputBuffers()
        try {
            inputBuffers[0].writeFloat(floatInput)
            model.run(inputBuffers, outputBuffers)
            val rawEmbedding = outputBuffers[0].readFloat()
            return@withContext EmbeddingMath.l2Normalize(rawEmbedding)
        } finally {
            inputBuffers.forEach { runCatching { it.close() } }
            outputBuffers.forEach { runCatching { it.close() } }
        }
    }

    fun close() {
        runCatching { compiledModel?.close() }
        compiledModel = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "mobilefacenet.tflite"
        const val INPUT_SIZE = 112
        const val CHANNELS = 3
        private const val IMAGE_MEAN = 128.0f
        private const val IMAGE_STD = 128.0f
    }
}
