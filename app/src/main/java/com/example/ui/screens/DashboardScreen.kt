package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.GradeCatalog
import com.example.model.Homework
import com.example.model.ParentNotification
import com.example.model.Student
import com.example.model.Teacher
import com.example.model.TimetableSlot
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.ClassGradeSelectorBar
import com.example.ui.components.EmptyStateCard

@Composable
fun DashboardScreen(
    userProfile: UserProfile?,
    linkedTeacher: Teacher?,
    activeRole: UserRole,
    selectedGrade: Int,
    selectedDivision: String,
    selectedDateKey: String,
    studentsState: UiState<List<Student>>,
    teachersState: UiState<List<Teacher>>,
    timetableState: UiState<List<TimetableSlot>>,
    attendanceState: UiState<List<AttendanceRecord>>,
    homeworksState: UiState<List<Homework>>,
    notificationsState: UiState<List<ParentNotification>>,
    currentUserId: String,
    onRoleSelected: (UserRole) -> Unit,
    onGradeSelected: (Int) -> Unit,
    onDivisionSelected: (String) -> Unit,
    onNavigateToAttendance: () -> Unit,
    onNavigateToTimetable: () -> Unit,
    onNavigateToHomework: () -> Unit,
    onNavigateToAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    val students = (studentsState as? UiState.Success)?.data ?: emptyList()
    val teachers = (teachersState as? UiState.Success)?.data ?: emptyList()
    val timetable = (timetableState as? UiState.Success)?.data ?: emptyList()
    val attendance = (attendanceState as? UiState.Success)?.data ?: emptyList()
    val homeworks = (homeworksState as? UiState.Success)?.data ?: emptyList()
    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()

    val classKey = GradeCatalog.classKey(selectedGrade, selectedDivision)
    val classStudents = students.filter { it.classKey == classKey }
    val todayAttendance = attendance.filter { it.dateKey == selectedDateKey && it.classKey == classKey }
    val presentCount = todayAttendance.count { it.status == AttendanceStatus.PRESENT.name }
    val absentCount = todayAttendance.count { it.status == AttendanceStatus.ABSENT.name }
    val unreadNotifCount = notifications.count { currentUserId !in it.readByUids }
    val classHomeworks = homeworks.filter { it.classKey == classKey }
    val classTimetable = timetable.filter { it.classKey == classKey }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header Banner
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_banner),
                            contentDescription = stringResource(id = R.string.hero_banner_desc),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clip(RoundedCornerShape(24.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            ) {
                                IconButton(
                                    onClick = onSignOut,
                                    modifier = Modifier.testTag("sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "लॉगआउट",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                        ) {
                            val greetingName = linkedTeacher?.name
                                ?: userProfile?.displayName?.ifBlank { "वापरकर्ता" }
                                ?: "वापरकर्ता"
                            Text(
                                text = "नमस्कार, $greetingName",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (linkedTeacher != null) {
                                    "नोंदणीकृत शिक्षक • ${linkedTeacher.subject} (${linkedTeacher.teacherCode})"
                                } else {
                                    "${activeRole.marathiLabel} विभाग • ${GradeCatalog.classDisplay(selectedGrade, selectedDivision)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }

            // Portal / View Mode Switcher
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "पोर्टल विभाग निवडा",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UserRole.entries.forEach { role ->
                            val selected = role == activeRole
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (role == UserRole.ADMIN) {
                                        onNavigateToAdmin()
                                    } else {
                                        onRoleSelected(role)
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (role) {
                                            UserRole.TEACHER -> Icons.Rounded.School
                                            UserRole.PARENT -> Icons.Rounded.Person
                                            UserRole.ADMIN -> Icons.Rounded.AdminPanelSettings
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = role.marathiLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("role_chip_${role.name}")
                            )
                        }
                    }
                }
            }

            // Grade 1-12 Selector
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "वर्ग निवड (इयत्ता १ ली ते १२ वी)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        ClassGradeSelectorBar(
                            selectedGrade = selectedGrade,
                            selectedDivision = selectedDivision,
                            onGradeSelected = onGradeSelected,
                            onDivisionSelected = onDivisionSelected
                        )
                    }
                }
            }

            // Live Stats Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        title = "वर्ग विद्यार्थी",
                        value = GradeCatalog.toMarathiNumber(classStudents.size),
                        subtitle = GradeCatalog.classDisplay(selectedGrade, selectedDivision),
                        icon = Icons.Rounded.Groups,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "आजची उपस्थिती",
                        value = "${GradeCatalog.toMarathiNumber(presentCount)}/${GradeCatalog.toMarathiNumber(classStudents.size)}",
                        subtitle = "अनुपस्थित: ${GradeCatalog.toMarathiNumber(absentCount)}",
                        icon = Icons.Rounded.Checklist,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        title = "नवीन सूचना",
                        value = GradeCatalog.toMarathiNumber(unreadNotifCount),
                        subtitle = "एकूण सूचना: ${GradeCatalog.toMarathiNumber(notifications.size)}",
                        icon = Icons.Rounded.NotificationsActive,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = "नोंदवलेले शिक्षक",
                        value = GradeCatalog.toMarathiNumber(teachers.count { it.active }),
                        subtitle = "गृहपाठ: ${GradeCatalog.toMarathiNumber(classHomeworks.size)}",
                        icon = Icons.Rounded.School,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Quick Actions
            item {
                Text(
                    text = "जलद कृती (Quick Actions)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionCard(
                        title = "विद्यार्थी उपस्थिती नोंदवा",
                        subtitle = "अनुपस्थित पालकांना एक-क्लिक वर त्वरित संदेश पाठवा",
                        icon = Icons.Rounded.Checklist,
                        onClick = onNavigateToAttendance,
                        testTag = "quick_action_attendance"
                    )
                    QuickActionCard(
                        title = "वेळापत्रक पहा व नोंदवा",
                        subtitle = "${GradeCatalog.classDisplay(selectedGrade, selectedDivision)} — ${GradeCatalog.toMarathiNumber(classTimetable.size)} तासिका नोंदवल्या",
                        icon = Icons.Rounded.CalendarMonth,
                        onClick = onNavigateToTimetable,
                        testTag = "quick_action_timetable"
                    )
                    QuickActionCard(
                        title = "गृहपाठ व पालक सूचना",
                        subtitle = "गृहपाठ देताच विद्यार्थ्यांना तत्काळ नोटिफिकेशन मिळते",
                        icon = Icons.AutoMirrored.Rounded.Assignment,
                        onClick = onNavigateToHomework,
                        testTag = "quick_action_homework"
                    )
                    QuickActionCard(
                        title = "ऍडमिन व प्रवेश नियंत्रण पॅनेल",
                        subtitle = "शिक्षक लॉगिन, विद्यार्थी प्रवेश (१ ते १२) व पासवर्ड नियंत्रण",
                        icon = Icons.Rounded.AdminPanelSettings,
                        onClick = onNavigateToAdmin,
                        testTag = "quick_action_admin"
                    )
                }
            }

            // Empty helper if school has 0 students yet
            if (students.isEmpty() && teachers.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "शाळेची सुरुवात करण्यासाठी सज्ज!",
                        subtitle = "प्रथम 'ऍडमिन' विभागात जा (डिफॉल्ट पासवर्ड: 9784) आणि शिक्षक व विद्यार्थ्यांची नोंदणी करा किंवा नमुना डेटा भरा.",
                        actionLabel = "ऍडमिन पॅनेल उघडा",
                        onAction = onNavigateToAdmin
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor
                )
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
