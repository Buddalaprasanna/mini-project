package com.smartattendance.ai.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.viewmodel.SettingsViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var firstPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var replaceOnRestore by remember { mutableStateOf(false) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.restoreBackup(uri, replaceExisting = replaceOnRestore)
    }

    val twoPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 2)
    ) { uris ->
        if (uris.size >= 2) {
            firstPhotoUri = uris[0]
            viewModel.compareTwoPhotos(uris[0], uris[1])
        }
    }

    if (showPinSetupDialog) {
        SetAdminPinDialog(
            onSave = { pin ->
                viewModel.enableAdminPin(pin)
                showPinSetupDialog = false
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Settings & Calibration",
            style = MaterialTheme.typography.headlineSmall
        )

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.statusMessage?.let { msg ->
            FeedbackBanner(msg, isError = false, onDismiss = viewModel::clearMessages)
        }
        state.errorMessage?.let { msg ->
            FeedbackBanner(msg, isError = true, onDismiss = viewModel::clearMessages)
        }

        // Recognition thresholds
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Recognition Thresholds (Cosine Similarity)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                Text("Confirmed Match Threshold: ${String.format(Locale.US, "%.2f", settings.confirmedThreshold)}")
                Slider(
                    value = settings.confirmedThreshold,
                    onValueChange = { viewModel.updateThresholds(it, settings.uncertainThreshold, settings.minConfidenceMargin) },
                    valueRange = 0.50f..0.92f
                )

                Text("Uncertain (Manual Review) Threshold: ${String.format(Locale.US, "%.2f", settings.uncertainThreshold)}")
                Slider(
                    value = settings.uncertainThreshold,
                    onValueChange = { viewModel.updateThresholds(settings.confirmedThreshold, it, settings.minConfidenceMargin) },
                    valueRange = 0.35f..0.85f
                )

                Text("Minimum Margin Over Runner-Up: ${String.format(Locale.US, "%.2f", settings.minConfidenceMargin)}")
                Slider(
                    value = settings.minConfidenceMargin,
                    onValueChange = { viewModel.updateThresholds(settings.confirmedThreshold, settings.uncertainThreshold, it) },
                    valueRange = 0.0f..0.20f
                )

                OutlinedButton(onClick = viewModel::resetThresholdDefaults) {
                    Text("Reset Threshold Defaults")
                }
            }
        }

        // Empirical Calibration Guide & Analyzer
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Threshold Calibration Tool", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Do not rely on an unverified threshold. Register multiple photos per student across varied lighting/angles, then measure genuine (same-person) vs impostor (different-person) cosine similarities on your camera.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = viewModel::analyzeRegisteredDistributions,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Analyze Database")
                    }
                    OutlinedButton(
                        onClick = {
                            twoPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test 2 Photos")
                    }
                }

                state.calibrationMetrics?.let { m ->
                    Text(
                        text = buildString {
                            append("Genuine pairs (${m.genuinePairCount}): ")
                            append("min=${m.genuineMin?.let { String.format(Locale.US, "%.3f", it) } ?: "N/A"}, ")
                            append("mean=${m.genuineMean?.let { String.format(Locale.US, "%.3f", it) } ?: "N/A"}\n")
                            append("Impostor pairs (${m.impostorPairCount}): ")
                            append("max=${m.impostorMax?.let { String.format(Locale.US, "%.3f", it) } ?: "N/A"}, ")
                            append("mean=${m.impostorMean?.let { String.format(Locale.US, "%.3f", it) } ?: "N/A"}")
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (m.suggestedConfirmedThreshold != null && m.suggestedUncertainThreshold != null) {
                        Button(
                            onClick = {
                                viewModel.updateThresholds(
                                    m.suggestedConfirmedThreshold,
                                    m.suggestedUncertainThreshold,
                                    settings.minConfidenceMargin
                                )
                            }
                        ) {
                            Text(
                                "Apply Suggested (${String.format(Locale.US, "%.2f", m.suggestedConfirmedThreshold)} / ${String.format(Locale.US, "%.2f", m.suggestedUncertainThreshold)})"
                            )
                        }
                    }
                }

                state.pairwiseComparison?.let { cmp ->
                    Text(
                        text = "2-Photo Test -> Cosine similarity: ${String.format(Locale.US, "%.3f", cmp.cosineSimilarity)} | Euclidean distance: ${String.format(Locale.US, "%.3f", cmp.euclideanDistance)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Temporal consistency & camera options
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Attendance & Camera Behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                Text("Consistent Frames Before Auto-Mark: ${settings.requiredConsistentFrames}")
                Slider(
                    value = settings.requiredConsistentFrames.toFloat(),
                    onValueChange = {
                        viewModel.updateRuntimeOptions(
                            consistentFrames = it.roundToInt(),
                            windowMs = settings.consistencyWindowMs,
                            frameIntervalMs = settings.frameIntervalMs,
                            frontCameraDefault = settings.useFrontCameraByDefault
                        )
                    },
                    valueRange = 1f..6f,
                    steps = 4
                )

                Text("Frame Analysis Interval: ${settings.frameIntervalMs} ms (higher saves battery/heat)")
                Slider(
                    value = settings.frameIntervalMs.toFloat(),
                    onValueChange = {
                        viewModel.updateRuntimeOptions(
                            consistentFrames = settings.requiredConsistentFrames,
                            windowMs = settings.consistencyWindowMs,
                            frameIntervalMs = it.roundToInt().toLong(),
                            frontCameraDefault = settings.useFrontCameraByDefault
                        )
                    },
                    valueRange = 200f..1000f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Use Front Camera by Default")
                    Switch(
                        checked = settings.useFrontCameraByDefault,
                        onCheckedChange = {
                            viewModel.updateRuntimeOptions(
                                consistentFrames = settings.requiredConsistentFrames,
                                windowMs = settings.consistencyWindowMs,
                                frameIntervalMs = settings.frameIntervalMs,
                                frontCameraDefault = it
                            )
                        }
                    )
                }
            }
        }

        // Security, PIN & Backup/Restore
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Security, Backup & Privacy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Admin PIN Lock", fontWeight = FontWeight.Medium)
                        Text(
                            "Protects student records, deletions, backups, and threshold settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (settings.adminPinEnabled) {
                        OutlinedButton(onClick = viewModel::disableAdminPin) {
                            Text("Disable PIN")
                        }
                    } else {
                        Button(onClick = { showPinSetupDialog = true }) {
                            Text("Set PIN")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Replace existing data when restoring")
                    Switch(
                        checked = replaceOnRestore,
                        onCheckedChange = { replaceOnRestore = it }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { backupExportLauncher.launch("smart_attendance_backup_${System.currentTimeMillis()}.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Backup JSON")
                    }
                    OutlinedButton(
                        onClick = { backupImportLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore JSON")
                    }
                }

                Text(
                    text = "Privacy Architecture: Facial embeddings are encrypted at rest with Android Keystore AES-256-GCM. No INTERNET permission is requested, and live camera video is never recorded or uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SetAdminPinDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Admin PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8); err = null },
                    label = { Text("Enter PIN (4-8 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(8); err = null },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
                if (err != null) {
                    Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        pin.length < 4 -> err = "PIN must be at least 4 digits."
                        pin != confirm -> err = "PINs do not match."
                        else -> onSave(pin)
                    }
                }
            ) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
