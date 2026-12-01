package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.GradeCatalog
import com.example.model.Student
import com.example.model.UiState
import com.example.ui.components.ClassGradeSelectorBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun AttendanceScreen(
    selectedGrade: Int,
    selectedDivision: String,
    selectedDateKey: String,
    isBusy: Boolean,
    studentsState: UiState<List<Student>>,
    attendanceState: UiState<List<AttendanceRecord>>,
    onGradeSelected: (Int) -> Unit,
    onDivisionSelected: (String) -> Unit,
    onDateSelected: (String) -> Unit,
    onMarkAttendance: (Student, AttendanceStatus) -> Unit,
    onSendOneClickAbsentAlert: (Student) -> Unit,
    onSendBulkAbsentAlerts: (List<Student>) -> Unit,
    onNavigateToAdmin: () -> Unit
) {
    val context = LocalContext.current

    when (studentsState) {
        is UiState.Loading -> LoadingStateBox("विद्यार्थी उपस्थिती यादी लोड होत आहे...")
        is UiState.Error -> ErrorStateCard(studentsState.message)
        is UiState.Success -> {
            val allStudents = studentsState.data
            val classKey = GradeCatalog.classKey(selectedGrade, selectedDivision)
            val classStudents = allStudents.filter { it.classKey == classKey }
            val attendanceMap = ((attendanceState as? UiState.Success)?.data ?: emptyList())
                .filter { it.dateKey == selectedDateKey && it.classKey == classKey }
                .associateBy { it.studentId }

            val absentUnnotifiedStudents = classStudents.filter { student ->
                val record = attendanceMap[student.id]
                record?.status == AttendanceStatus.ABSENT.name && !record.parentNotified
            }

            val dateChoices = rememberDateChoices()

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "विद्यार्थी उपस्थिती विभाग",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            ClassGradeSelectorBar(
                                selectedGrade = selectedGrade,
                                selectedDivision = selectedDivision,
                                onGradeSelected = onGradeSelected,
                                onDivisionSelected = onDivisionSelected
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "तारीख",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                dateChoices.forEach { (key, label) ->
                                    FilterChip(
                                        selected = key == selectedDateKey,
                                        onClick = { onDateSelected(key) },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("date_chip_$key")
                                    )
                                }
                            }
                        }
                    }

                    // Bulk 1-Click Absent Notification Banner
                    if (absentUnnotifiedStudents.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "${GradeCatalog.toMarathiNumber(absentUnnotifiedStudents.size)} अनुपस्थित विद्यार्थ्यांच्या पालकांना संदेश प्रलंबित आहे",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Button(
                                        onClick = { onSendBulkAbsentAlerts(absentUnnotifiedStudents) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("send_bulk_absent_alerts_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("सर्व अनुपस्थित पालकांना एका क्लिकवर पाठवा")
                                    }
                                }
                            }
                        }
                    }

                    if (classStudents.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "${GradeCatalog.classDisplay(selectedGrade, selectedDivision)} मध्ये विद्यार्थी नाहीत",
                                subtitle = "उपस्थिती नोंदवण्यासाठी कृपया ऍडमिन पॅनेलमधून या इयत्तेतील विद्यार्थ्यांची नोंदणी करा.",
                                actionLabel = "विद्यार्थी जोडा (ऍडमिन)",
                                onAction = onNavigateToAdmin
                            )
                        }
                    } else {
                        items(classStudents, key = { it.id }) { student ->
                            val record = attendanceMap[student.id]
                            val currentStatus = record?.let { AttendanceStatus.fromRaw(it.status) }
                            val isAbsent = currentStatus == AttendanceStatus.ABSENT
                            val notified = record?.parentNotified == true

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isAbsent) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("attendance_student_card_${student.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${GradeCatalog.toMarathiNumber(student.rollNumber)}. ${student.name}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "पालक: ${student.parentName} • ${student.parentPhone.ifBlank { "फोन नाही" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (notified) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.tertiaryContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "कळवले",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AttendanceStatus.entries.forEach { status ->
                                            val selected = currentStatus == status
                                            val chipColors = when (status) {
                                                AttendanceStatus.PRESENT -> FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.tertiary,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiary
                                                )
                                                AttendanceStatus.ABSENT -> FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.error,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onError
                                                )
                                                AttendanceStatus.LATE -> FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                                )
                                            }
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onMarkAttendance(student, status) },
                                                label = {
                                                    Text(
                                                        text = status.marathiLabel,
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                },
                                                colors = chipColors,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("att_${status.name}_${student.id}")
                                            )
                                        }
                                    }

                                    // 1-Click Absent Message to Parent + optional SMS intent
                                    if (isAbsent) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { onSendOneClickAbsentAlert(student) },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.error
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("one_click_absent_alert_${student.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.NotificationsActive,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (notified) "पुन्हा संदेश पाठवा" else "पालकांना संदेश पाठवा"
                                                )
                                            }
                                            if (student.parentPhone.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val smsText = "नमस्कार ${student.parentName}, आपला पाल्य ${student.name} आज दि. $selectedDateKey रोजी शाळेत अनुपस्थित आहे. - माझीशाळा नॅशनल"
                                                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                                                            data = Uri.parse("smsto:${student.parentPhone}")
                                                            putExtra("sms_body", smsText)
                                                        }
                                                        runCatching { context.startActivity(intent) }
                                                    },
                                                    modifier = Modifier.testTag("sms_absent_button_${student.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Sms,
                                                        contentDescription = "SMS पाठवा",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun rememberDateChoices(): List<Pair<String, String>> {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val today = fmt.format(cal.time)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterday = fmt.format(cal.time)
    return listOf(
        today to "आज ($today)",
        yesterday to "काल"
    )
}
