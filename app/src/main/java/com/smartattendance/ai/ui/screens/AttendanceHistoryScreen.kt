package com.smartattendance.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.ui.components.StatusBadge
import com.smartattendance.ai.ui.components.formatEpochDateTime
import com.smartattendance.ai.ui.components.formatEpochTime
import com.smartattendance.ai.ui.theme.ConfirmedGreen
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.ui.theme.UncertainAmber
import com.smartattendance.ai.ui.theme.UnknownRed
import com.smartattendance.ai.viewmodel.HistoryReportsViewModel
import java.util.Locale

@Composable
fun AttendanceHistoryScreen(
    viewModel: HistoryReportsViewModel,
    onOpenReports: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                Text(
                    text = "Attendance History",
                    style = MaterialTheme.typography.headlineSmall
                )
                Button(onClick = onOpenReports) {
                    Icon(Icons.Default.Assessment, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export")
                }
            }
        }

        state.statusMessage?.let { msg ->
            item { FeedbackBanner(msg, isError = false, onDismiss = viewModel::clearMessages) }
        }
        state.errorMessage?.let { msg ->
            item { FeedbackBanner(msg, isError = true, onDismiss = viewModel::clearMessages) }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.filter.studentQuery,
                        onValueChange = viewModel::setStudentQuery,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text("Filter by Student Name or USN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.availableDates.isNotEmpty()) {
                        Text("Filter by Date", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.filter.dateFilter.isBlank(),
                                    onClick = { viewModel.setDateFilter("") },
                                    label = { Text("All Dates") }
                                )
                            }
                            items(state.availableDates) { date ->
                                FilterChip(
                                    selected = state.filter.dateFilter == date,
                                    onClick = { viewModel.setDateFilter(date) },
                                    label = { Text(date) }
                                )
                            }
                        }
                    }

                    if (state.availableClasses.isNotEmpty()) {
                        Text("Filter by Class / Section", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.filter.classFilter.isBlank(),
                                    onClick = { viewModel.setClassFilter("") },
                                    label = { Text("All Classes") }
                                )
                            }
                            items(state.availableClasses) { cls ->
                                FilterChip(
                                    selected = state.filter.classFilter == cls,
                                    onClick = { viewModel.setClassFilter(cls) },
                                    label = { Text(cls) }
                                )
                            }
                        }
                    }

                    if (state.availableTeachers.isNotEmpty()) {
                        Text("Filter by Teacher", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.filter.teacherFilter.isBlank(),
                                    onClick = { viewModel.setTeacherFilter("") },
                                    label = { Text("All Teachers") }
                                )
                            }
                            items(state.availableTeachers) { tName ->
                                FilterChip(
                                    selected = state.filter.teacherFilter == tName,
                                    onClick = { viewModel.setTeacherFilter(tName) },
                                    label = { Text(tName) }
                                )
                            }
                        }
                    }

                    if (state.sessions.isNotEmpty()) {
                        Text("Filter by Session", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.filter.sessionIdFilter == null,
                                    onClick = { viewModel.setSessionFilter(null) },
                                    label = { Text("All Sessions") }
                                )
                            }
                            items(state.sessions, key = { it.id }) { session ->
                                FilterChip(
                                    selected = state.filter.sessionIdFilter == session.id,
                                    onClick = { viewModel.setSessionFilter(session.id) },
                                    label = { Text("${session.title} (${session.dateKey})") }
                                )
                            }
                        }
                    }

                    OutlinedButton(onClick = viewModel::clearFilters) {
                        Text("Reset Filters")
                    }
                }
            }
        }

        if (state.sessions.isNotEmpty()) {
            item {
                Text(
                    text = "Sessions (${state.sessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(state.sessions, key = { "session_${it.id}" }) { session ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(session.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    append(formatEpochDateTime(session.startedAt))
                                    if (session.teacherName.isNotBlank()) {
                                        append(" • Teacher: ${session.teacherName} (${session.teacherCode})")
                                    }
                                    if (session.subject.isNotBlank()) {
                                        append(" • ${session.subject}")
                                    }
                                    append(" • Unknowns: ${session.unknownFaceCount}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteSession(session.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete session", tint = UnknownRed)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Attendance Records (${state.filteredRecords.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (state.filteredRecords.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No attendance records match the selected filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.filteredRecords, key = { it.id }) { rec ->
                val sessionTitle = state.sessionsById[rec.sessionId]?.title ?: "Session #${rec.sessionId}"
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
                                text = "${rec.studentName} (${rec.studentUsn})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val teacherLabel = rec.teacherName.ifBlank {
                                state.sessionsById[rec.sessionId]?.teacherName.orEmpty()
                            }
                            Text(
                                text = buildString {
                                    append("${rec.department} • ${rec.classSection} • $sessionTitle")
                                    if (teacherLabel.isNotBlank()) {
                                        append(" • Prof. $teacherLabel")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${rec.dateKey} at ${formatEpochTime(rec.markedAt)} • Sim ${String.format(Locale.US, "%.2f", rec.similarityScore)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyPrimary
                            )
                        }
                        val badgeColor = if (rec.recognitionStatus == RecognitionStatus.CONFIRMED) {
                            ConfirmedGreen
                        } else {
                            UncertainAmber
                        }
                        StatusBadge(
                            text = if (rec.recognitionStatus == RecognitionStatus.CONFIRMED) "CONFIRMED" else "MANUAL",
                            color = badgeColor
                        )
                    }
                }
            }
        }
    }
}
