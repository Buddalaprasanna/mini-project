package com.smartattendance.ai.viewmodel

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.attendance.LiveAttendanceStats
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.data.preferences.AppSettings
import com.smartattendance.ai.data.repository.TeacherSummary
import com.smartattendance.ai.ml.FaceAlignment
import com.smartattendance.ai.ml.FaceMatchResult
import com.smartattendance.ai.ml.MatchThresholdConfig
import com.smartattendance.ai.ml.MatchTier
import com.smartattendance.ai.ml.RegisteredStudentProfile
import com.smartattendance.ai.ml.RegistrationFaceValidation
import com.smartattendance.ai.ml.TemporalConsistencyTracker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class DetectedFaceOverlay(
    val trackId: Int,
    val boundingBox: RectF,
    val label: String,
    val usn: String?,
    val tier: MatchTier,
    val similarity: Float,
    val consistencyStreak: Int,
    val requiredStreak: Int,
    val isMarkedPresent: Boolean
)

data class PendingVerificationItem(
    val student: RegisteredStudentProfile,
    val similarity: Float,
    val detectedAtMillis: Long
)

data class LiveAttendanceUiState(
    val isCameraStarted: Boolean = false,
    val useFrontCamera: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val overlays: List<DetectedFaceOverlay> = emptyList(),
    val activeSession: AttendanceSessionEntity? = null,
    val sessionRecords: List<AttendanceRecordEntity> = emptyList(),
    val stats: LiveAttendanceStats = LiveAttendanceStats(),
    val pendingVerifications: List<PendingVerificationItem> = emptyList(),
    val registeredClasses: List<String> = emptyList(),
    val selectedClassFilter: String = "",
    val sessionTitleInput: String = "",
    val teachers: List<TeacherSummary> = emptyList(),
    val selectedTeacherId: Long? = null,
    val subjectInput: String = "",
    val verifiedTeacherId: Long? = null,
    val inferenceLatencyMs: Long = 0L,
    val statusBanner: String? = null
)

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
class LiveAttendanceViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _cameraStarted = MutableStateFlow(false)
    private val _useFrontCamera = MutableStateFlow(container.settingsStore.settings.value.useFrontCameraByDefault)
    private val _overlays = MutableStateFlow<List<DetectedFaceOverlay>>(emptyList())
    private val _frameDims = MutableStateFlow(0 to 0)
    private val _pendingVerifications = MutableStateFlow<Map<Long, PendingVerificationItem>>(emptyMap())
    private val _selectedClassFilter = MutableStateFlow("")
    private val _sessionTitleInput = MutableStateFlow("")
    private val _selectedTeacherId = MutableStateFlow<Long?>(null)
    private val _subjectInput = MutableStateFlow("")
    private val _verifiedTeacherId = MutableStateFlow<Long?>(null)
    private val _latencyMs = MutableStateFlow(0L)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val profilesState: StateFlow<List<RegisteredStudentProfile>> =
        container.studentRepository.observeRegisteredProfiles()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val sessionRecordsFlow = container.attendanceSessionManager.activeSession
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList())
            else container.attendanceRepository.observeRecordsForSession(session.id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val settingsFlow: StateFlow<AppSettings> = container.settingsStore.settings

    private var tracker = TemporalConsistencyTracker()
    private var lastTrackerConfig: Pair<Int, Long>? = null
    private val isProcessingFrame = AtomicBoolean(false)
    private var lastProcessedClockMs = 0L
    private val countedUnknownTrackIds = mutableSetOf<Int>()

    private data class CoreSnapshot(
        val cameraStarted: Boolean,
        val frontCamera: Boolean,
        val dims: Pair<Int, Int>,
        val overlays: List<DetectedFaceOverlay>,
        val session: AttendanceSessionEntity?,
        val records: List<AttendanceRecordEntity>
    )

    private val coreSnapshotFlow = combine(
        _cameraStarted,
        _useFrontCamera,
        _frameDims,
        _overlays,
        container.attendanceSessionManager.activeSession
    ) { cameraStarted, front, dims, overlays, session ->
        CoreSnapshot(cameraStarted, front, dims, overlays, session, emptyList())
    }.combine(sessionRecordsFlow) { core, records ->
        core.copy(records = records)
    }

    private data class SessionSetupSnapshot(
        val classes: List<String>,
        val classFilter: String,
        val titleInput: String,
        val teachers: List<TeacherSummary>,
        val selectedTeacherId: Long?,
        val subjectInput: String,
        val verifiedTeacherId: Long?
    )

    private val sessionSetupFlow = combine(
        container.studentRepository.observeDistinctClasses(),
        _selectedClassFilter,
        _sessionTitleInput,
        container.teacherRepository.observeTeacherSummaries(),
        _selectedTeacherId
    ) { classes, classFilter, titleInput, teachers, selectedTeacherId ->
        SessionSetupSnapshot(
            classes = classes,
            classFilter = classFilter,
            titleInput = titleInput,
            teachers = teachers,
            selectedTeacherId = selectedTeacherId,
            subjectInput = "",
            verifiedTeacherId = null
        )
    }.combine(_subjectInput) { snap, subj ->
        snap.copy(subjectInput = subj)
    }.combine(_verifiedTeacherId) { snap, verifiedId ->
        snap.copy(verifiedTeacherId = verifiedId)
    }

    val uiState: StateFlow<LiveAttendanceUiState> = combine(
        coreSnapshotFlow,
        profilesState,
        _pendingVerifications,
        sessionSetupFlow,
        _latencyMs,
        _statusBanner
    ) { values ->
        val core = values[0] as CoreSnapshot
        @Suppress("UNCHECKED_CAST")
        val profiles = values[1] as List<RegisteredStudentProfile>
        @Suppress("UNCHECKED_CAST")
        val pendingMap = values[2] as Map<Long, PendingVerificationItem>
        val setup = values[3] as SessionSetupSnapshot
        val latency = values[4] as Long
        val banner = values[5] as String?

        val filteredRegisteredCount = if (setup.classFilter.isBlank()) {
            profiles.size
        } else {
            profiles.count { it.classSection.equals(setup.classFilter, ignoreCase = true) }
        }

        LiveAttendanceUiState(
            isCameraStarted = core.cameraStarted,
            useFrontCamera = core.frontCamera,
            frameWidth = core.dims.first,
            frameHeight = core.dims.second,
            overlays = core.overlays,
            activeSession = core.session,
            sessionRecords = core.records,
            stats = container.attendanceSessionManager.computeStats(
                totalRegistered = filteredRegisteredCount,
                sessionRecords = core.records,
                session = core.session
            ),
            pendingVerifications = pendingMap.values.sortedByDescending { it.detectedAtMillis },
            registeredClasses = setup.classes,
            selectedClassFilter = setup.classFilter,
            sessionTitleInput = setup.titleInput,
            teachers = setup.teachers,
            selectedTeacherId = setup.selectedTeacherId,
            subjectInput = setup.subjectInput,
            verifiedTeacherId = setup.verifiedTeacherId,
            inferenceLatencyMs = latency,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LiveAttendanceUiState()
    )

    init {
        viewModelScope.launch {
            container.attendanceSessionManager.restoreOpenSessionIfAny()
            runCatching { container.faceRecognitionEngine.ensureInitialized() }
            container.authSessionManager.activeUser.collect { user ->
                if (user is com.smartattendance.ai.auth.ActiveUser.TeacherUser) {
                    _selectedTeacherId.value = user.teacher.id
                    if (user.verifiedByFace) {
                        _verifiedTeacherId.value = user.teacher.id
                    }
                    if (_subjectInput.value.isBlank() && user.teacher.subjects.isNotBlank()) {
                        _subjectInput.value = user.teacher.subjects.substringBefore(",").trim()
                    }
                }
            }
        }
    }

    fun startCamera() {
        _cameraStarted.value = true
        _statusBanner.value = null
    }

    fun stopCamera() {
        _cameraStarted.value = false
        _overlays.value = emptyList()
        tracker.clear()
        countedUnknownTrackIds.clear()
    }

    fun toggleCameraLens() {
        _useFrontCamera.update { !it }
        _overlays.value = emptyList()
        tracker.clear()
        countedUnknownTrackIds.clear()
    }

    fun updateSessionTitle(title: String) {
        _sessionTitleInput.value = title
    }

    fun updateClassFilter(classSection: String) {
        _selectedClassFilter.value = classSection
    }

    fun selectTeacher(teacherId: Long?) {
        _selectedTeacherId.value = teacherId
        if (_verifiedTeacherId.value != teacherId) {
            _verifiedTeacherId.value = null
        }
    }

    fun updateSubject(subject: String) {
        _subjectInput.value = subject
    }

    fun verifyTeacherByBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val profiles = container.teacherRepository.getTeacherRecognitionProfiles()
            if (profiles.isEmpty()) {
                _statusBanner.value = "Register a teacher with face photos first to use face verification."
                return@launch
            }
            when (val v = container.faceDetectorService.detectForRegistration(bitmap)) {
                is RegistrationFaceValidation.Rejected -> {
                    _statusBanner.value = v.reason
                }
                is RegistrationFaceValidation.Valid -> {
                    val emb = runCatching {
                        container.faceRecognitionEngine.extractEmbedding(v.alignedFaceBitmap)
                    }.getOrNull()
                    if (emb == null) {
                        _statusBanner.value = "Teacher embedding extraction failed."
                        return@launch
                    }
                    val settings = settingsFlow.value
                    val match = container.faceMatcher.match(
                        queryEmbedding = emb,
                        profiles = profiles,
                        config = MatchThresholdConfig(
                            confirmedThreshold = settings.confirmedThreshold,
                            uncertainThreshold = settings.uncertainThreshold,
                            minMargin = settings.minConfidenceMargin
                        )
                    )
                    if (match.tier == MatchTier.CONFIRMED && match.student != null) {
                        _selectedTeacherId.value = match.student.studentId
                        _verifiedTeacherId.value = match.student.studentId
                        _statusBanner.value = "Teacher verified by face: ${match.student.name} (${match.student.usn})."
                    } else {
                        _statusBanner.value = "Could not confirm teacher identity cleanly (similarity ${"%.2f".format(match.similarity)})."
                    }
                }
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun startAttendanceSession() {
        viewModelScope.launch {
            _pendingVerifications.value = emptyMap()
            countedUnknownTrackIds.clear()
            tracker.clear()
            val selectedTeacher = uiState.value.teachers.firstOrNull { it.id == _selectedTeacherId.value }
            val isVerified = selectedTeacher != null && _verifiedTeacherId.value == selectedTeacher.id
            val session = container.attendanceSessionManager.startSession(
                title = _sessionTitleInput.value,
                classFilter = _selectedClassFilter.value,
                teacherId = selectedTeacher?.id,
                teacherCode = selectedTeacher?.teacherCode.orEmpty(),
                teacherName = selectedTeacher?.name.orEmpty(),
                subject = _subjectInput.value,
                teacherVerifiedByFace = isVerified
            )
            _statusBanner.value = "Session '${session.title}' started."
        }
    }

    fun pauseAttendanceSession() {
        viewModelScope.launch {
            container.attendanceSessionManager.pauseSession()
            _statusBanner.value = "Attendance paused."
        }
    }

    fun resumeAttendanceSession() {
        viewModelScope.launch {
            container.attendanceSessionManager.resumeSession()
            _statusBanner.value = "Attendance resumed."
        }
    }

    fun stopAttendanceSession() {
        viewModelScope.launch {
            container.attendanceSessionManager.stopSession()
            _pendingVerifications.value = emptyMap()
            _statusBanner.value = "Attendance session stopped and saved."
        }
    }

    fun confirmPendingVerification(studentId: Long) {
        val pending = _pendingVerifications.value[studentId] ?: return
        viewModelScope.launch {
            val inserted = container.attendanceSessionManager.recordConfirmedRecognition(
                student = pending.student,
                similarity = pending.similarity,
                manualConfirmation = true
            )
            _pendingVerifications.update { it - studentId }
            _statusBanner.value = if (inserted) {
                "Manually confirmed ${pending.student.name} (${pending.student.usn}) present."
            } else {
                "${pending.student.name} is already marked present or session is not active."
            }
        }
    }

    fun rejectPendingVerification(studentId: Long) {
        _pendingVerifications.update { it - studentId }
    }

    @OptIn(ExperimentalGetImage::class)
    fun analyzeCameraFrame(imageProxy: ImageProxy) {
        val settings = settingsFlow.value
        val nowClock = SystemClock.elapsedRealtime()
        if (nowClock - lastProcessedClockMs < settings.frameIntervalMs ||
            !isProcessingFrame.compareAndSet(false, true)
        ) {
            imageProxy.close()
            return
        }
        lastProcessedClockMs = nowClock

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val isFront = _useFrontCamera.value

        val uprightBitmap = runCatching {
            val raw = imageProxy.toBitmap()
            transformBitmap(raw, rotationDegrees, mirrorHorizontal = isFront)
        }.getOrNull()

        imageProxy.close()

        if (uprightBitmap == null) {
            isProcessingFrame.set(false)
            return
        }

        viewModelScope.launch {
            val startTime = SystemClock.elapsedRealtime()
            try {
                val cfgPair = settings.requiredConsistentFrames to settings.consistencyWindowMs
                if (lastTrackerConfig != cfgPair) {
                    tracker = TemporalConsistencyTracker(
                        requiredConsistentFrames = settings.requiredConsistentFrames,
                        windowMs = settings.consistencyWindowMs
                    )
                    lastTrackerConfig = cfgPair
                }

                val faces = container.faceDetectorService.detectForLiveFrame(
                    InputImage.fromBitmap(uprightBitmap, 0)
                )

                val activeSession = container.attendanceSessionManager.activeSession.value
                val activeClassFilter = activeSession?.classFilter?.takeIf { it.isNotBlank() }
                    ?: _selectedClassFilter.value.takeIf { it.isNotBlank() }

                val allProfiles = profilesState.value
                val candidateProfiles = if (activeClassFilter == null) {
                    allProfiles
                } else {
                    allProfiles.filter { it.classSection.equals(activeClassFilter, ignoreCase = true) }
                }

                val matchConfig = MatchThresholdConfig(
                    confirmedThreshold = settings.confirmedThreshold,
                    uncertainThreshold = settings.uncertainThreshold,
                    minMargin = settings.minConfidenceMargin
                )

                val markedIds = sessionRecordsFlow.value.map { it.studentId }.toSet()
                val newOverlays = mutableListOf<DetectedFaceOverlay>()

                faces.forEachIndexed { index, face ->
                    val trackId = face.trackingId ?: (10_000 + index)
                    val aligned = FaceAlignment.extractAlignedFaceBitmap(uprightBitmap, face)
                    val embedding = container.faceRecognitionEngine.extractEmbedding(aligned)
                    if (aligned !== uprightBitmap) aligned.recycle()

                    val match: FaceMatchResult = container.faceMatcher.match(
                        queryEmbedding = embedding,
                        profiles = candidateProfiles,
                        config = matchConfig
                    )

                    val isConsistent = tracker.recordObservation(trackId, match)
                    val streak = tracker.currentStreak(trackId)

                    when (match.tier) {
                        MatchTier.CONFIRMED -> {
                            val student = match.student!!
                            container.attendanceSessionManager.noteRecognizedStudent(student.studentId)
                            var isMarked = markedIds.contains(student.studentId)
                            if (isConsistent && activeSession?.status == SessionStatus.ACTIVE && !isMarked) {
                                val inserted = container.attendanceSessionManager.recordConfirmedRecognition(
                                    student = student,
                                    similarity = match.similarity,
                                    manualConfirmation = false
                                )
                                if (inserted) isMarked = true
                            }
                            newOverlays.add(
                                DetectedFaceOverlay(
                                    trackId = trackId,
                                    boundingBox = RectF(face.boundingBox),
                                    label = student.name,
                                    usn = student.usn,
                                    tier = MatchTier.CONFIRMED,
                                    similarity = match.similarity,
                                    consistencyStreak = streak,
                                    requiredStreak = settings.requiredConsistentFrames,
                                    isMarkedPresent = isMarked
                                )
                            )
                        }
                        MatchTier.UNCERTAIN -> {
                            val student = match.student!!
                            val alreadyMarked = markedIds.contains(student.studentId)
                            if (activeSession?.status == SessionStatus.ACTIVE && !alreadyMarked) {
                                _pendingVerifications.update { current ->
                                    current + (student.studentId to PendingVerificationItem(
                                        student = student,
                                        similarity = match.similarity,
                                        detectedAtMillis = System.currentTimeMillis()
                                    ))
                                }
                            }
                            newOverlays.add(
                                DetectedFaceOverlay(
                                    trackId = trackId,
                                    boundingBox = RectF(face.boundingBox),
                                    label = "Uncertain: ${student.name}",
                                    usn = student.usn,
                                    tier = MatchTier.UNCERTAIN,
                                    similarity = match.similarity,
                                    consistencyStreak = 0,
                                    requiredStreak = settings.requiredConsistentFrames,
                                    isMarkedPresent = alreadyMarked
                                )
                            )
                        }
                        MatchTier.UNKNOWN -> {
                            if (activeSession?.status == SessionStatus.ACTIVE &&
                                countedUnknownTrackIds.add(trackId)
                            ) {
                                container.attendanceSessionManager.recordUnknownDetection()
                            }
                            newOverlays.add(
                                DetectedFaceOverlay(
                                    trackId = trackId,
                                    boundingBox = RectF(face.boundingBox),
                                    label = "Unknown Person",
                                    usn = null,
                                    tier = MatchTier.UNKNOWN,
                                    similarity = match.similarity,
                                    consistencyStreak = 0,
                                    requiredStreak = settings.requiredConsistentFrames,
                                    isMarkedPresent = false
                                )
                            )
                        }
                    }
                }

                _frameDims.value = uprightBitmap.width to uprightBitmap.height
                _overlays.value = newOverlays
                _latencyMs.value = SystemClock.elapsedRealtime() - startTime
            } catch (_: Exception) {
                // Keep live analysis resilient to occasional malformed frames
            } finally {
                uprightBitmap.recycle()
                isProcessingFrame.set(false)
            }
        }
    }

    private fun transformBitmap(source: Bitmap, rotationDegrees: Int, mirrorHorizontal: Boolean): Bitmap {
        if (rotationDegrees == 0 && !mirrorHorizontal) return source
        val matrix = Matrix()
        if (rotationDegrees != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        if (mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LiveAttendanceViewModel(container) as T
            }
    }
}
