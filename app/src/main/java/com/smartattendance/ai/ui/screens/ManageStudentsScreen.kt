package com.smartattendance.ai.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.smartattendance.ai.data.repository.StudentSummary
import com.smartattendance.ai.ui.components.CameraCaptureDialog
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.ui.components.StatusBadge
import com.smartattendance.ai.ui.components.formatEpochDateTime
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.ui.theme.UnknownRed
import com.smartattendance.ai.viewmodel.ManageStudentsViewModel

@Composable
fun ManageStudentsScreen(
    viewModel: ManageStudentsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingStudent by remember { mutableStateOf<StudentSummary?>(null) }
    var deletingStudent by remember { mutableStateOf<StudentSummary?>(null) }
    var photoTargetStudent by remember { mutableStateOf<StudentSummary?>(null) }
    var showCameraForStudent by remember { mutableStateOf<StudentSummary?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        val target = photoTargetStudent
        if (target != null && uris.isNotEmpty()) {
            viewModel.addPhotosToStudent(target.id, target.usn, uris)
        }
        photoTargetStudent = null
    }

    showCameraForStudent?.let { target ->
        CameraCaptureDialog(
            onPhotoCaptured = { bmp -> viewModel.addCapturedPhotoToStudent(target.id, target.usn, bmp) },
            onDismiss = { showCameraForStudent = null }
        )
    }

    editingStudent?.let { student ->
        EditStudentDialog(
            student = student,
            onSave = { usn, name, dept, cls ->
                viewModel.updateStudent(student.id, usn, name, dept, cls)
                editingStudent = null
            },
            onDismiss = { editingStudent = null }
        )
    }

    deletingStudent?.let { student ->
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text("Delete Student & Embeddings") },
            text = {
                Text("Permanently remove ${student.name} (${student.usn}) and all stored facial embeddings and attendance records?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteStudent(student.id)
                        deletingStudent = null
                    }
                ) {
                    Text("Delete", color = UnknownRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStudent = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Manage Students (${state.students.size})",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateSearch,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search by name, USN, department, or class") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.errorMessage?.let { msg ->
            FeedbackBanner(message = msg, isError = true, onDismiss = viewModel::clearFeedback)
        }
        state.statusMessage?.let { msg ->
            FeedbackBanner(message = msg, isError = false, onDismiss = viewModel::clearFeedback)
        }

        if (state.students.isEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No matching students found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.students, key = { it.id }) { student ->
                    val thumbBitmap = remember(student.thumbnailPath) {
                        student.thumbnailPath?.let { path ->
                            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap.asImageBitmap(),
                                        contentDescription = student.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(NavyPrimary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = NavyPrimary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = student.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${student.usn} • ${student.department} • ${student.classSection}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Registered: ${formatEpochDateTime(student.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = "${student.embeddingCount} faces",
                                    color = NavyPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoTargetStudent = student
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+Gallery")
                                }
                                OutlinedButton(
                                    onClick = { showCameraForStudent = student },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+Camera")
                                }
                                IconButton(onClick = { editingStudent = student }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit student")
                                }
                                IconButton(onClick = { deletingStudent = student }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete student", tint = UnknownRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditStudentDialog(
    student: StudentSummary,
    onSave: (usn: String, name: String, dept: String, cls: String) -> Unit,
    onDismiss: () -> Unit
) {
    var usn by remember { mutableStateOf(student.usn) }
    var name by remember { mutableStateOf(student.name) }
    var dept by remember { mutableStateOf(student.department) }
    var cls by remember { mutableStateOf(student.classSection) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Student") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true)
                OutlinedTextField(value = usn, onValueChange = { usn = it }, label = { Text("USN / ID") }, singleLine = true)
                OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") }, singleLine = true)
                OutlinedTextField(value = cls, onValueChange = { cls = it }, label = { Text("Class / Section") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(usn, name, dept, cls) },
                enabled = name.isNotBlank() && usn.isNotBlank() && dept.isNotBlank() && cls.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
