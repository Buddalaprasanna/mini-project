package com.smartattendance.ai.ui.screens

import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.auth.ActiveUser
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.ui.components.MetricCard
import com.smartattendance.ai.ui.components.StatusBadge
import com.smartattendance.ai.ui.components.formatEpochDateTime
import com.smartattendance.ai.ui.components.formatEpochTime
import com.smartattendance.ai.ui.theme.ConfirmedGreen
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.ui.theme.TealSecondary
import com.smartattendance.ai.ui.theme.UncertainAmber
import com.smartattendance.ai.viewmodel.ProfileViewModel
import java.util.Locale

@Composable
fun UserProfileScreen(
    viewModel: ProfileViewModel,
    onOpenLiveAttendance: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (val user = state.activeUser) {
            is ActiveUser.StudentUser -> {
                val student = user.student
                item {
                    val thumb = remember(student.thumbnailPath) {
                        student.thumbnailPath?.let { path ->
                            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = student.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = student.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Text(
                                        text = "USN: ${student.usn} • ${student.department} (${student.classSection})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                    )
                                    Text(
                                        text = "Registered: ${formatEpochDateTime(student.createdAt)} • ${student.embeddingCount} face sample(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            if (user.verifiedByFace) {
                                Spacer(modifier = Modifier.height(10.dp))
                                StatusBadge(text = "Face Verified Login", color = ConfirmedGreen)
                            }
                        }
                    }
                }

                item {
                    val distinctSubjects = state.studentRecords
                        .mapNotNull { rec ->
                            rec.subject.ifBlank { state.sessionsById[rec.sessionId]?.subject.orEmpty() }
                                .takeIf { it.isNotBlank() }
                        }
                        .distinct()
                        .size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "Classes Attended",
                            value = state.studentRecords.size.toString(),
                            icon = Icons.Default.CheckCircle,
                            accentColor = ConfirmedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "Subjects",
                            value = distinctSubjects.toString(),
                            icon = Icons.Default.History,
                            accentColor = TealSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.searchFilter,
                        onValueChange = viewModel::updateSearch,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Filter my attendance by date, subject, or teacher") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Text(
                        text = "My Attendance History (${state.studentRecords.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (state.studentRecords.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No attendance records found for your profile yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(state.studentRecords, key = { it.id }) { rec ->
                        val session = state.sessionsById[rec.sessionId]
                        val sessionTitle = session?.title ?: "Session #${rec.sessionId}"
                        val subject = rec.subject.ifBlank { session?.subject.orEmpty() }
                        val teacherName = rec.teacherName.ifBlank { session?.teacherName.orEmpty() }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (subject.isNotBlank()) "$subject ($sessionTitle)" else sessionTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (teacherName.isNotBlank()) {
                                        Text(
                                            text = "Teacher: $teacherName",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${rec.dateKey} at ${formatEpochTime(rec.markedAt)} • Sim ${String.format(Locale.US, "%.2f", rec.similarityScore)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary
                                    )
                                }
                                StatusBadge(
                                    text = if (rec.recognitionStatus == RecognitionStatus.CONFIRMED) "PRESENT" else "MANUAL",
                                    color = if (rec.recognitionStatus == RecognitionStatus.CONFIRMED) ConfirmedGreen else UncertainAmber
                                )
                            }
                        }
                    }
                }
            }

            is ActiveUser.TeacherUser -> {
                val teacher = user.teacher
                item {
                    val thumb = remember(teacher.thumbnailPath) {
                        teacher.thumbnailPath?.let { path ->
                            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = TealSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = teacher.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.School,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = teacher.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                    Text(
                                        text = "${teacher.teacherCode} • ${teacher.designation} • ${teacher.department}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.9f)
                                    )
                                    if (teacher.subjects.isNotBlank()) {
                                        Text(
                                            text = "Subjects: ${teacher.subjects}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(
                                    text = "${teacher.embeddingCount} face sample(s)",
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                                if (user.verifiedByFace) {
                                    StatusBadge(text = "Face Verified", color = MaterialTheme.colorScheme.onSecondary)
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "Sessions Conducted",
                            value = state.teacherSessions.size.toString(),
                            icon = Icons.Default.VerifiedUser,
                            accentColor = NavyPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (onOpenLiveAttendance != null) {
                            Button(
                                onClick = onOpenLiveAttendance,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(78.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Start Class Session")
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.searchFilter,
                        onValueChange = viewModel::updateSearch,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Search my conducted sessions by title, subject, or date") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Text(
                        text = "My Conducted Sessions (${state.teacherSessions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (state.teacherSessions.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "You haven't conducted any attendance sessions yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(state.teacherSessions, key = { it.id }) { session ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(session.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = listOfNotNull(
                                            formatEpochDateTime(session.startedAt),
                                            session.subject.takeIf { it.isNotBlank() },
                                            session.classFilter.takeIf { it.isNotBlank() }?.let { "Class $it" }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = session.status.name,
                                    color = when (session.status) {
                                        SessionStatus.ACTIVE -> ConfirmedGreen
                                        SessionStatus.PAUSED -> UncertainAmber
                                        SessionStatus.STOPPED -> TealSecondary
                                    }
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    Text(
                        text = "Not signed in to a specific Teacher or Student profile.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = viewModel::logout,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Switch Account / Logout")
            }
        }
    }
}
