package com.smartattendance.ai.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.data.repository.TeacherSummary
import com.smartattendance.ai.ui.components.CameraCaptureDialog
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.ui.components.StatusBadge
import com.smartattendance.ai.ui.theme.ConfirmedGreen
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.ui.theme.TealSecondary
import com.smartattendance.ai.ui.theme.UnknownRed
import com.smartattendance.ai.viewmodel.TeachersViewModel

@Composable
fun TeachersScreen(
    viewModel: TeachersViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showFormCamera by remember { mutableStateOf(false) }
    var showVerifyCamera by remember { mutableStateOf(false) }
    var addPhotoTarget by remember { mutableStateOf<TeacherSummary?>(null) }
    var editingTeacher by remember { mutableStateOf<TeacherSummary?>(null) }
    var deletingTeacher by remember { mutableStateOf<TeacherSummary?>(null) }

    val formGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        viewModel.addFormPhotoUris(uris)
    }

    if (showFormCamera) {
        CameraCaptureDialog(
            onPhotoCaptured = { bmp -> viewModel.addFormCapturedBitmap(bmp) },
            onDismiss = { showFormCamera = false }
        )
    }

    if (showVerifyCamera) {
        CameraCaptureDialog(
            onPhotoCaptured = { bmp -> viewModel.verifyTeacherByBitmap(bmp) },
            onDismiss = { showVerifyCamera = false }
        )
    }

    addPhotoTarget?.let { target ->
        CameraCaptureDialog(
            onPhotoCaptured = { bmp -> viewModel.addCapturedPhotoToTeacher(target.id, target.teacherCode, bmp) },
            onDismiss = { addPhotoTarget = null }
        )
    }

    editingTeacher?.let { teacher ->
        EditTeacherDialog(
            teacher = teacher,
            onSave = { code, name, dept, desig, subj ->
                viewModel.updateTeacher(teacher.id, code, name, dept, desig, subj)
                editingTeacher = null
            },
            onDismiss = { editingTeacher = null }
        )
    }

    deletingTeacher?.let { teacher ->
        AlertDialog(
            onDismissRequest = { deletingTeacher = null },
            title = { Text("Delete Teacher Profile") },
            text = { Text("Remove ${teacher.name} (${teacher.teacherCode}) and their stored facial embeddings?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTeacher(teacher.id)
                        deletingTeacher = null
                    }
                ) {
                    Text("Delete", color = UnknownRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTeacher = null }) { Text("Cancel") }
            }
        )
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Teachers & Faculty (${state.teachers.size})",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Register faculty for session tracking, report attribution, and optional face verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = { showVerifyCamera = true }) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Verify Face")
                }
            }
        }

        if (state.isProcessing) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        state.errorMessage?.let { msg ->
            item { FeedbackBanner(msg, isError = true, onDismiss = viewModel::clearMessages) }
        }
        state.statusMessage?.let { msg ->
            item { FeedbackBanner(msg, isError = false, onDismiss = viewModel::clearMessages) }
        }

        // Teacher Quick Reference Guide Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Teacher Quick Reference",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "1. Register your faculty profile below (add 2-3 face photos if you want Face Check-In).\n" +
                            "2. Register students in the Register tab (2-4 clear front photos each).\n" +
                            "3. Open Live -> select Conducting Teacher, Subject & Class -> Start Camera -> Start Attendance.\n" +
                            "4. Confirm or reject amber 'Uncertain' matches manually; green boxes auto-mark after 3 consistent frames.\n" +
                            "5. Stop Attendance when done, then export CSV or Excel (.xlsx) in History -> Export (includes Teacher & Subject columns).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Register Teacher Form
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Add Teacher Profile",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = state.formName,
                        onValueChange = viewModel::updateFormName,
                        label = { Text("Teacher Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = state.formTeacherCode,
                            onValueChange = viewModel::updateFormCode,
                            label = { Text("Faculty ID *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.formDepartment,
                            onValueChange = viewModel::updateFormDepartment,
                            label = { Text("Department *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = state.formDesignation,
                            onValueChange = viewModel::updateFormDesignation,
                            label = { Text("Designation *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.formSubjects,
                            onValueChange = viewModel::updateFormSubjects,
                            label = { Text("Subjects") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Optional Faculty Face Photos (${state.validFormSamples} valid)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                formGalleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Photos")
                        }
                        OutlinedButton(
                            onClick = { showFormCamera = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AddAPhoto, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Use Camera")
                        }
                    }

                    if (state.formPhotos.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(state.formPhotos, key = { it.id }) { photo ->
                                val borderColor = if (photo.isValid) ConfirmedGreen else UnknownRed
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .width(140.dp)
                                        .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Box {
                                            Image(
                                                bitmap = photo.previewBitmap.asImageBitmap(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(95.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            IconButton(
                                                onClick = { viewModel.removeFormPhoto(photo.id) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(26.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "Remove")
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (photo.isValid) Icons.Default.CheckCircle else Icons.Default.Error,
                                                contentDescription = null,
                                                tint = borderColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (photo.isValid) "Accepted" else "Rejected",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = borderColor
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.formConsentChecked,
                                onCheckedChange = viewModel::setFormConsent
                            )
                            Text(
                                text = "Teacher consents to local AES-256 encrypted facial embedding storage.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Button(
                        onClick = viewModel::registerTeacher,
                        enabled = !state.isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Teacher Profile")
                    }
                }
            }
        }

        // Registered Teachers List
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search teachers by name, Faculty ID, dept, or subject") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.teachers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No teachers registered yet. Add a faculty profile above for session reference and optional face verification.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.teachers, key = { it.id }) { teacher ->
                val thumb = remember(teacher.thumbnailPath) {
                    teacher.thumbnailPath?.let { path ->
                        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                    }
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = teacher.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(TealSecondary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.School, contentDescription = null, tint = TealSecondary)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = teacher.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${teacher.teacherCode} • ${teacher.designation} • ${teacher.department}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (teacher.subjects.isNotBlank()) {
                                    Text(
                                        text = "Subjects: ${teacher.subjects}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary
                                    )
                                }
                            }
                            StatusBadge(
                                text = "${teacher.embeddingCount} faces",
                                color = TealSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { addPhotoTarget = teacher },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+Face Photo")
                            }
                            IconButton(onClick = { editingTeacher = teacher }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit teacher")
                            }
                            IconButton(onClick = { deletingTeacher = teacher }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete teacher", tint = UnknownRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditTeacherDialog(
    teacher: TeacherSummary,
    onSave: (code: String, name: String, dept: String, desig: String, subjects: String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf(teacher.teacherCode) }
    var name by remember { mutableStateOf(teacher.name) }
    var dept by remember { mutableStateOf(teacher.department) }
    var desig by remember { mutableStateOf(teacher.designation) }
    var subjects by remember { mutableStateOf(teacher.subjects) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Teacher") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Faculty ID") }, singleLine = true)
                OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") }, singleLine = true)
                OutlinedTextField(value = desig, onValueChange = { desig = it }, label = { Text("Designation") }, singleLine = true)
                OutlinedTextField(value = subjects, onValueChange = { subjects = it }, label = { Text("Subjects") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(code, name, dept, desig, subjects) },
                enabled = name.isNotBlank() && code.isNotBlank() && dept.isNotBlank() && desig.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
