package com.smartattendance.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.ml.MatchTier
import com.smartattendance.ai.ui.components.CameraCaptureDialog
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.ui.components.MetricCard
import com.smartattendance.ai.ui.components.StatusBadge
import com.smartattendance.ai.ui.components.formatEpochTime
import com.smartattendance.ai.ui.theme.ConfirmedGreen
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.ui.theme.TealSecondary
import com.smartattendance.ai.ui.theme.UncertainAmber
import com.smartattendance.ai.ui.theme.UnknownRed
import com.smartattendance.ai.viewmodel.DetectedFaceOverlay
import com.smartattendance.ai.viewmodel.LiveAttendanceViewModel
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

@Composable
fun LiveAttendanceScreen(
    viewModel: LiveAttendanceViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var showTeacherVerifyCamera by remember { mutableStateOf(false) }

    if (showTeacherVerifyCamera) {
        CameraCaptureDialog(
            onPhotoCaptured = { bmp -> viewModel.verifyTeacherByBitmap(bmp) },
            onDismiss = { showTeacherVerifyCamera = false }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.startCamera()
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(state.isCameraStarted, state.useFrontCamera, hasCameraPermission) {
        var provider: ProcessCameraProvider? = null
        if (state.isCameraStarted && hasCameraPermission) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analyzer ->
                        analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                            viewModel.analyzeCameraFrame(imageProxy)
                        }
                    }
                val selector = if (state.useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                runCatching {
                    provider?.unbindAll()
                    provider?.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            runCatching { provider?.unbindAll() }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Live Attendance",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    val sessionStatus = state.activeSession?.status?.name ?: "NO ACTIVE SESSION"
                    Text(
                        text = "Session: $sessionStatus • Inference: ${state.inferenceLatencyMs} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.isCameraStarted) {
                    Row {
                        IconButton(onClick = viewModel::toggleCameraLens) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera")
                        }
                        IconButton(onClick = viewModel::stopCamera) {
                            Icon(Icons.Default.VideocamOff, contentDescription = "Stop camera", tint = UnknownRed)
                        }
                    }
                }
            }
        }

        state.statusBanner?.let { banner ->
            item {
                FeedbackBanner(
                    message = banner,
                    isError = false,
                    onDismiss = viewModel::clearBanner
                )
            }
        }

        // Camera preview + bounding box overlay
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0F172A)),
                contentAlignment = Alignment.Center
            ) {
                if (state.isCameraStarted && hasCameraPermission) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                    FaceBoundingBoxOverlay(
                        overlays = state.overlays,
                        frameWidth = state.frameWidth,
                        frameHeight = state.frameHeight,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (state.activeSession?.status == SessionStatus.PAUSED) {
                        Surface(
                            color = UncertainAmber.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        ) {
                            Text(
                                text = "ATTENDANCE PAUSED",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (hasCameraPermission) {
                                "Tap Start Camera to begin live face detection & MobileFaceNet recognition."
                            } else {
                                "Camera permission is required for live face recognition."
                            },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                if (hasCameraPermission) {
                                    viewModel.startCamera()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Start Camera")
                        }
                    }
                }
            }
        }

        // Session setup & Start/Pause/Resume/Stop controls
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val session = state.activeSession
                    if (session == null || session.status == SessionStatus.STOPPED) {
                        OutlinedTextField(
                            value = state.sessionTitleInput,
                            onValueChange = viewModel::updateSessionTitle,
                            label = { Text("Session Title (optional, e.g. CS-5A Morning)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.subjectInput,
                            onValueChange = viewModel::updateSubject,
                            label = { Text("Subject / Course (optional, for Teacher Reference)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (state.teachers.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Conducting Teacher", style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = { showTeacherVerifyCamera = true }) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Verify Teacher Face")
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = state.selectedTeacherId == null,
                                        onClick = { viewModel.selectTeacher(null) },
                                        label = { Text("Unassigned") }
                                    )
                                }
                                items(state.teachers, key = { it.id }) { teacher ->
                                    val verifiedTag = if (state.verifiedTeacherId == teacher.id) " ✓Face" else ""
                                    FilterChip(
                                        selected = state.selectedTeacherId == teacher.id,
                                        onClick = { viewModel.selectTeacher(teacher.id) },
                                        label = { Text("${teacher.name} (${teacher.teacherCode})$verifiedTag") }
                                    )
                                }
                            }
                        }
                        if (state.registeredClasses.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = state.selectedClassFilter.isBlank(),
                                        onClick = { viewModel.updateClassFilter("") },
                                        label = { Text("All Classes") }
                                    )
                                }
                                items(state.registeredClasses) { cls ->
                                    FilterChip(
                                        selected = state.selectedClassFilter == cls,
                                        onClick = { viewModel.updateClassFilter(cls) },
                                        label = { Text(cls) }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = viewModel::startAttendanceSession,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start Attendance")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (session.teacherName.isNotBlank() || session.subject.isNotBlank()) {
                                    val verifiedLabel = if (session.teacherVerifiedByFace) " (Face Verified)" else ""
                                    Text(
                                        text = listOfNotNull(
                                            session.teacherName.takeIf { it.isNotBlank() }?.let { "Teacher: $it (${session.teacherCode})$verifiedLabel" },
                                            session.subject.takeIf { it.isNotBlank() }?.let { "Subject: $it" }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NavyPrimary
                                    )
                                }
                                if (session.classFilter.isNotBlank()) {
                                    Text(
                                        text = "Filtered class: ${session.classFilter}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusBadge(
                                text = session.status.name,
                                color = if (session.status == SessionStatus.ACTIVE) ConfirmedGreen else UncertainAmber
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (session.status == SessionStatus.ACTIVE) {
                                OutlinedButton(
                                    onClick = viewModel::pauseAttendanceSession,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pause Attendance")
                                }
                            } else if (session.status == SessionStatus.PAUSED) {
                                Button(
                                    onClick = viewModel::resumeAttendanceSession,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Resume Attendance")
                                }
                            }
                            Button(
                                onClick = viewModel::stopAttendanceSession,
                                colors = ButtonDefaults.buttonColors(containerColor = UnknownRed),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Attendance")
                            }
                        }
                    }
                }
            }
        }

        // 4 Summary Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Total Registered",
                        value = state.stats.totalRegistered.toString(),
                        icon = Icons.Default.Group,
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "Recognized",
                        value = state.stats.recognizedCount.toString(),
                        icon = Icons.Default.Face,
                        accentColor = TealSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "Students Present",
                        value = state.stats.presentCount.toString(),
                        icon = Icons.Default.CheckCircle,
                        accentColor = ConfirmedGreen,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = "Unknown Faces",
                        value = state.stats.unknownFaceCount.toString(),
                        icon = Icons.Default.PersonOff,
                        accentColor = UnknownRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Manual verification for uncertain matches
        if (state.pendingVerifications.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = UncertainAmber.copy(alpha = 0.1f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Manual Verification Required (${state.pendingVerifications.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = UncertainAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Uncertain matches are never auto-recorded. Confirm identity visually before marking present.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        state.pendingVerifications.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.student.name} (${item.student.usn})",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Similarity: ${String.format(Locale.US, "%.2f", item.similarity)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = UncertainAmber
                                    )
                                }
                                IconButton(onClick = { viewModel.confirmPendingVerification(item.student.studentId) }) {
                                    Icon(Icons.Default.Check, contentDescription = "Confirm Present", tint = ConfirmedGreen)
                                }
                                IconButton(onClick = { viewModel.rejectPendingVerification(item.student.studentId) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Reject", tint = UnknownRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Attendance List (with 5 requested columns)
        item {
            Text(
                text = "Live Attendance List (${state.sessionRecords.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                if (state.sessionRecords.isEmpty()) {
                    Text(
                        text = "No students marked present in the current session yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    val hScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .horizontalScroll(hScroll)
                            .padding(12.dp)
                    ) {
                        Row(modifier = Modifier.padding(bottom = 8.dp)) {
                            TableCell("Student Name", 150.dp, bold = true)
                            TableCell("USN", 115.dp, bold = true)
                            TableCell("Recognition Status", 145.dp, bold = true)
                            TableCell("Attendance Status", 130.dp, bold = true)
                            TableCell("Time Marked Present", 130.dp, bold = true)
                        }
                        HorizontalDivider()
                        state.sessionRecords.forEach { rec ->
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TableCell(rec.studentName, 150.dp)
                                TableCell(rec.studentUsn, 115.dp)
                                TableCell(
                                    "${rec.recognitionStatus.name} (${String.format(Locale.US, "%.2f", rec.similarityScore)})",
                                    145.dp
                                )
                                TableCell(rec.attendanceStatus.name, 130.dp)
                                TableCell(formatEpochTime(rec.markedAt), 130.dp)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(text: String, width: androidx.compose.ui.unit.Dp, bold: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .width(width)
            .padding(end = 8.dp)
    )
}

@Composable
private fun FaceBoundingBoxOverlay(
    overlays: List<DetectedFaceOverlay>,
    frameWidth: Int,
    frameHeight: Int,
    modifier: Modifier = Modifier
) {
    val textPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
    }
    val subPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 27f
            isAntiAlias = true
        }
    }
    val labelBgPaint = remember {
        Paint().apply {
            style = Paint.Style.FILL
        }
    }

    Canvas(modifier = modifier) {
        if (frameWidth <= 0 || frameHeight <= 0 || overlays.isEmpty()) return@Canvas

        // Matches PreviewView.ScaleType.FILL_CENTER geometry
        val scale = max(size.width / frameWidth.toFloat(), size.height / frameHeight.toFloat())
        val offsetX = (size.width - frameWidth * scale) / 2f
        val offsetY = (size.height - frameHeight * scale) / 2f

        for (item in overlays) {
            val left = item.boundingBox.left * scale + offsetX
            val top = item.boundingBox.top * scale + offsetY
            val right = item.boundingBox.right * scale + offsetX
            val bottom = item.boundingBox.bottom * scale + offsetY

            val boxColor = when (item.tier) {
                MatchTier.CONFIRMED -> ConfirmedGreen
                MatchTier.UNCERTAIN -> UncertainAmber
                MatchTier.UNKNOWN -> UnknownRed
            }

            drawRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(4f), (bottom - top).coerceAtLeast(4f)),
                style = Stroke(width = 5f)
            )

            val simPct = (item.similarity * 100).toInt()
            val primaryLine = if (item.usn != null) {
                "${item.label} (${item.usn})"
            } else {
                item.label
            }
            val secondaryLine = when (item.tier) {
                MatchTier.CONFIRMED -> {
                    val stateTag = if (item.isMarkedPresent) "PRESENT" else "${item.consistencyStreak}/${item.requiredStreak}"
                    "Match $simPct% • $stateTag"
                }
                MatchTier.UNCERTAIN -> "Uncertain $simPct% • Verify below"
                MatchTier.UNKNOWN -> "No match ($simPct%)"
            }

            val boxWidth = max(textPaint.measureText(primaryLine), subPaint.measureText(secondaryLine)) + 24f
            val labelTop = (top - 78f).coerceAtLeast(4f)
            labelBgPaint.color = boxColor.copy(alpha = 0.88f).toArgb()

            drawContext.canvas.nativeCanvas.apply {
                drawRoundRect(
                    left,
                    labelTop,
                    left + boxWidth,
                    labelTop + 72f,
                    12f,
                    12f,
                    labelBgPaint
                )
                drawText(primaryLine, left + 12f, labelTop + 34f, textPaint)
                drawText(secondaryLine, left + 12f, labelTop + 62f, subPaint)
            }
        }
    }
}
