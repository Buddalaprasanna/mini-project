package com.smartattendance.ai.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartattendance.ai.ui.components.FeedbackBanner
import com.smartattendance.ai.ui.components.MetricCard
import com.smartattendance.ai.ui.theme.ConfirmedGreen
import com.smartattendance.ai.ui.theme.NavyPrimary
import com.smartattendance.ai.viewmodel.HistoryReportsViewModel

@Composable
fun ReportsScreen(
    viewModel: HistoryReportsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val saveCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri, isExcel = false)
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri, isExcel = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Attendance Reports & Export",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Export the currently filtered attendance records to standard CSV or native Excel (.xlsx) workbooks generated on-device via FastExcel.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (state.isExporting) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.statusMessage?.let { msg ->
            FeedbackBanner(msg, isError = false, onDismiss = viewModel::clearMessages)
        }
        state.errorMessage?.let { msg ->
            FeedbackBanner(msg, isError = true, onDismiss = viewModel::clearMessages)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Records Ready",
                value = state.filteredRecords.size.toString(),
                icon = Icons.Default.TableChart,
                accentColor = NavyPrimary,
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Unique Students",
                value = state.filteredRecords.map { it.studentId }.distinct().size.toString(),
                icon = Icons.Default.TableChart,
                accentColor = ConfirmedGreen,
                modifier = Modifier.weight(1f)
            )
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Active Filter Scope", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = buildString {
                        append("Date: ${state.filter.dateFilter.ifBlank { "All" }}")
                        append(" • Class: ${state.filter.classFilter.ifBlank { "All" }}")
                        append(" • Teacher: ${state.filter.teacherFilter.ifBlank { "All" }}")
                        val sess = state.filter.sessionIdFilter?.let { state.sessionsById[it]?.title ?: "#$it" } ?: "All"
                        append(" • Session: $sess")
                        if (state.filter.studentQuery.isNotBlank()) {
                            append(" • Query: '${state.filter.studentQuery}'")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("CSV Export (.csv)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { saveCsvLauncher.launch("attendance_${System.currentTimeMillis()}.csv") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.buildShareIntent(isExcel = false) { intent ->
                                context.startActivity(android.content.Intent.createChooser(intent, "Share CSV Report"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share CSV")
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Excel Export (.xlsx)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { saveExcelLauncher.launch("attendance_${System.currentTimeMillis()}.xlsx") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Excel")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.buildShareIntent(isExcel = true) { intent ->
                                context.startActivity(android.content.Intent.createChooser(intent, "Share Excel Report"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Excel")
                    }
                }
            }
        }
    }
}
