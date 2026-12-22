package com.smartattendance.ai.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.smartattendance.ai.security.PinHasher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val confirmedThreshold: Float = DEFAULT_CONFIRMED_THRESHOLD,
    val uncertainThreshold: Float = DEFAULT_UNCERTAIN_THRESHOLD,
    val minConfidenceMargin: Float = DEFAULT_MIN_MARGIN,
    val requiredConsistentFrames: Int = DEFAULT_CONSISTENT_FRAMES,
    val consistencyWindowMs: Long = DEFAULT_CONSISTENCY_WINDOW_MS,
    val frameIntervalMs: Long = DEFAULT_FRAME_INTERVAL_MS,
    val useFrontCameraByDefault: Boolean = false,
    val adminPinEnabled: Boolean = false,
    val consentAccepted: Boolean = false
) {
    companion object {
        // Initial uncalibrated reference bounds for L2-normalized MobileFaceNet cosine similarity.
        // Users are guided in Settings -> Threshold Calibration to measure genuine vs impostor scores on their camera.
        const val DEFAULT_CONFIRMED_THRESHOLD = 0.72f
        const val DEFAULT_UNCERTAIN_THRESHOLD = 0.56f
        const val DEFAULT_MIN_MARGIN = 0.05f
        const val DEFAULT_CONSISTENT_FRAMES = 3
        const val DEFAULT_CONSISTENCY_WINDOW_MS = 3500L
        const val DEFAULT_FRAME_INTERVAL_MS = 350L
    }
}

class AppSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("smart_attendance_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadFromPrefs())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadFromPrefs(): AppSettings {
        val confirmed = prefs.getFloat(KEY_CONFIRMED_THRESHOLD, AppSettings.DEFAULT_CONFIRMED_THRESHOLD)
        val uncertain = prefs.getFloat(KEY_UNCERTAIN_THRESHOLD, AppSettings.DEFAULT_UNCERTAIN_THRESHOLD)
            .coerceAtMost(confirmed - 0.03f)
        return AppSettings(
            confirmedThreshold = confirmed,
            uncertainThreshold = uncertain,
            minConfidenceMargin = prefs.getFloat(KEY_MIN_MARGIN, AppSettings.DEFAULT_MIN_MARGIN),
            requiredConsistentFrames = prefs.getInt(KEY_CONSISTENT_FRAMES, AppSettings.DEFAULT_CONSISTENT_FRAMES),
            consistencyWindowMs = prefs.getLong(KEY_CONSISTENCY_WINDOW_MS, AppSettings.DEFAULT_CONSISTENCY_WINDOW_MS),
            frameIntervalMs = prefs.getLong(KEY_FRAME_INTERVAL_MS, AppSettings.DEFAULT_FRAME_INTERVAL_MS),
            useFrontCameraByDefault = prefs.getBoolean(KEY_FRONT_CAMERA, false),
            adminPinEnabled = prefs.getBoolean(KEY_ADMIN_PIN_ENABLED, false) &&
                !prefs.getString(KEY_ADMIN_PIN_HASH, null).isNullOrEmpty(),
            consentAccepted = prefs.getBoolean(KEY_CONSENT_ACCEPTED, false)
        )
    }

    fun updateThresholds(confirmedThreshold: Float, uncertainThreshold: Float, minMargin: Float) {
        val clampedConfirmed = confirmedThreshold.coerceIn(0.45f, 0.95f)
        val clampedUncertain = uncertainThreshold.coerceIn(0.30f, clampedConfirmed - 0.03f)
        val clampedMargin = minMargin.coerceIn(0.0f, 0.25f)
        prefs.edit()
            .putFloat(KEY_CONFIRMED_THRESHOLD, clampedConfirmed)
            .putFloat(KEY_UNCERTAIN_THRESHOLD, clampedUncertain)
            .putFloat(KEY_MIN_MARGIN, clampedMargin)
            .apply()
        _settings.value = loadFromPrefs()
    }

    fun updateRecognitionRuntime(
        requiredConsistentFrames: Int,
        consistencyWindowMs: Long,
        frameIntervalMs: Long,
        useFrontCameraByDefault: Boolean
    ) {
        prefs.edit()
            .putInt(KEY_CONSISTENT_FRAMES, requiredConsistentFrames.coerceIn(1, 8))
            .putLong(KEY_CONSISTENCY_WINDOW_MS, consistencyWindowMs.coerceIn(1000L, 10000L))
            .putLong(KEY_FRAME_INTERVAL_MS, frameIntervalMs.coerceIn(150L, 1500L))
            .putBoolean(KEY_FRONT_CAMERA, useFrontCameraByDefault)
            .apply()
        _settings.value = loadFromPrefs()
    }

    fun setConsentAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_CONSENT_ACCEPTED, accepted).apply()
        _settings.value = loadFromPrefs()
    }

    fun setAdminPin(pin: String) {
        require(pin.length >= 4) { "PIN must be at least 4 digits" }
        val salt = PinHasher.generateSaltBase64()
        val hash = PinHasher.hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_ADMIN_PIN_SALT, salt)
            .putString(KEY_ADMIN_PIN_HASH, hash)
            .putBoolean(KEY_ADMIN_PIN_ENABLED, true)
            .apply()
        _settings.value = loadFromPrefs()
    }

    fun disableAdminPin() {
        prefs.edit()
            .remove(KEY_ADMIN_PIN_SALT)
            .remove(KEY_ADMIN_PIN_HASH)
            .putBoolean(KEY_ADMIN_PIN_ENABLED, false)
            .apply()
        _settings.value = loadFromPrefs()
    }

    fun verifyAdminPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_ADMIN_PIN_SALT, null) ?: return false
        val expectedHash = prefs.getString(KEY_ADMIN_PIN_HASH, null) ?: return false
        return PinHasher.verifyPin(pin, salt, expectedHash)
    }

    fun resetDefaults() {
        prefs.edit()
            .putFloat(KEY_CONFIRMED_THRESHOLD, AppSettings.DEFAULT_CONFIRMED_THRESHOLD)
            .putFloat(KEY_UNCERTAIN_THRESHOLD, AppSettings.DEFAULT_UNCERTAIN_THRESHOLD)
            .putFloat(KEY_MIN_MARGIN, AppSettings.DEFAULT_MIN_MARGIN)
            .putInt(KEY_CONSISTENT_FRAMES, AppSettings.DEFAULT_CONSISTENT_FRAMES)
            .putLong(KEY_CONSISTENCY_WINDOW_MS, AppSettings.DEFAULT_CONSISTENCY_WINDOW_MS)
            .putLong(KEY_FRAME_INTERVAL_MS, AppSettings.DEFAULT_FRAME_INTERVAL_MS)
            .apply()
        _settings.value = loadFromPrefs()
    }

    companion object {
        private const val KEY_CONFIRMED_THRESHOLD = "confirmed_threshold"
        private const val KEY_UNCERTAIN_THRESHOLD = "uncertain_threshold"
        private const val KEY_MIN_MARGIN = "min_margin"
        private const val KEY_CONSISTENT_FRAMES = "consistent_frames"
        private const val KEY_CONSISTENCY_WINDOW_MS = "consistency_window_ms"
        private const val KEY_FRAME_INTERVAL_MS = "frame_interval_ms"
        private const val KEY_FRONT_CAMERA = "front_camera"
        private const val KEY_ADMIN_PIN_ENABLED = "admin_pin_enabled"
        private const val KEY_ADMIN_PIN_SALT = "admin_pin_salt"
        private const val KEY_ADMIN_PIN_HASH = "admin_pin_hash"
        private const val KEY_CONSENT_ACCEPTED = "consent_accepted"
    }
}
