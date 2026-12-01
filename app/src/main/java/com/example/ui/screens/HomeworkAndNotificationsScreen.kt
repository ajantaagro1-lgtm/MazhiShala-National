package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.GradeCatalog
import com.example.model.Homework
import com.example.model.NotificationType
import com.example.model.ParentNotification
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.ClassGradeSelectorBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox

@Composable
fun HomeworkAndNotificationsScreen(
    activeRole: UserRole,
    currentUserId: String,
    selectedGrade: Int,
    selectedDivision: String,
    isBusy: Boolean,
    homeworksState: UiState<List<Homework>>,
    notificationsState: UiState<List<ParentNotification>>,
    onGradeSelected: (Int) -> Unit,
    onDivisionSelected: (String) -> Unit,
    onCreateHomework: (
        grade: Int,
        division: String,
        subject: String,
        title: String,
        description: String,
        dueDate: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteHomework: (String) -> Unit,
    onMarkNotificationRead: (ParentNotification) -> Unit
) {
    var selectedTab by remember {
        mutableIntStateOf(if (activeRole == UserRole.PARENT) 1 else 0)
    }
    var showCreateHomeworkDialog by remember { mutableStateOf(false) }

    val canAssignHomework = activeRole != UserRole.PARENT

    Scaffold(
        floatingActionButton = {
            if (canAssignHomework && selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateHomeworkDialog = true },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("गृहपाठ द्या") },
                    modifier = Modifier.testTag("add_homework_fab")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "गृहपाठ व पालक सूचना",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { Text("गृहपाठ (Homework)") },
                            modifier = Modifier.testTag("tab_homework")
                        )
                        val unreadCount = ((notificationsState as? UiState.Success)?.data ?: emptyList())
                            .count { currentUserId !in it.readByUids }
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = {
                                Text(
                                    if (unreadCount > 0) {
                                        "पालक सूचना (${GradeCatalog.toMarathiNumber(unreadCount)})"
                                    } else {
                                        "पालक सूचना"
                                    }
                                )
                            },
                            modifier = Modifier.testTag("tab_notifications")
                        )
                    }
                    ClassGradeSelectorBar(
                        selectedGrade = selectedGrade,
                        selectedDivision = selectedDivision,
                        onGradeSelected = onGradeSelected,
                        onDivisionSelected = onDivisionSelected
                    )
                }

                if (selectedTab == 0) {
                    when (homeworksState) {
                        is UiState.Loading -> LoadingStateBox("गृहपाठ लोड होत आहे...")
                        is UiState.Error -> ErrorStateCard(homeworksState.message)
                        is UiState.Success -> {
                            val classKey = GradeCatalog.classKey(selectedGrade, selectedDivision)
                            val classHomeworks = homeworksState.data.filter { it.classKey == classKey }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (classHomeworks.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            title = "${GradeCatalog.classDisplay(selectedGrade, selectedDivision)} साठी गृहपाठ नाही",
                                            subtitle = "शिक्षकाने गृहपाठ दिल्यास सर्व विद्यार्थ्यांना तत्काळ नोटिफिकेशन मिळते.",
                                            icon = Icons.AutoMirrored.Rounded.Assignment,
                                            actionLabel = if (canAssignHomework) "नवीन गृहपाठ द्या" else null,
                                            onAction = if (canAssignHomework) {
                                                { showCreateHomeworkDialog = true }
                                            } else null
                                        )
                                    }
                                } else {
                                    items(classHomeworks, key = { it.id }) { hw ->
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 1.dp,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("homework_card_${hw.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = hw.subject,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (canAssignHomework && (hw.teacherUid == currentUserId || activeRole == UserRole.ADMIN)) {
                                                        IconButton(
                                                            onClick = { onDeleteHomework(hw.id) },
                                                            modifier = Modifier.testTag("delete_homework_${hw.id}")
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.Delete,
                                                                contentDescription = "हटवा",
                                                                tint = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = hw.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = hw.description,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "जमा तारीख: ${hw.dueDate} • शिक्षक: ${hw.teacherName}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    when (notificationsState) {
                        is UiState.Loading -> LoadingStateBox("सूचना लोड होत आहेत...")
                        is UiState.Error -> ErrorStateCard(notificationsState.message)
                        is UiState.Success -> {
                            val list = notificationsState.data
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (list.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            title = "कोणत्याही नवीन सूचना नाहीत",
                                            subtitle = "गृहपाठ, विद्यार्थी अनुपस्थिती किंवा शाळा सूचना येथे तत्काळ दिसतील.",
                                            icon = Icons.Rounded.NotificationsActive
                                        )
                                    }
                                } else {
                                    items(list, key = { it.id }) { notif ->
                                        val isRead = currentUserId in notif.readByUids
                                        val type = NotificationType.fromRaw(notif.type)
                                        val badgeContainer = when (type) {
                                            NotificationType.ABSENT_ALERT -> MaterialTheme.colorScheme.errorContainer
                                            NotificationType.HOMEWORK -> MaterialTheme.colorScheme.primaryContainer
                                            NotificationType.SCHOOL_NOTICE -> MaterialTheme.colorScheme.secondaryContainer
                                        }
                                        val badgeContent = when (type) {
                                            NotificationType.ABSENT_ALERT -> MaterialTheme.colorScheme.onErrorContainer
                                            NotificationType.HOMEWORK -> MaterialTheme.colorScheme.onPrimaryContainer
                                            NotificationType.SCHOOL_NOTICE -> MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                        Surface(
                                            onClick = { onMarkNotificationRead(notif) },
                                            shape = RoundedCornerShape(18.dp),
                                            color = if (isRead) {
                                                MaterialTheme.colorScheme.surface
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                            },
                                            border = BorderStroke(
                                                width = if (isRead) 1.dp else 1.5.dp,
                                                color = if (isRead) {
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("notification_card_${notif.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = badgeContainer
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (type == NotificationType.ABSENT_ALERT) {
                                                                    Icons.Rounded.WarningAmber
                                                                } else {
                                                                    Icons.Rounded.NotificationsActive
                                                                },
                                                                contentDescription = null,
                                                                tint = badgeContent,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = type.marathiLabel,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = badgeContent
                                                            )
                                                        }
                                                    }
                                                    if (isRead) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DoneAll,
                                                            contentDescription = "वाचलेले",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = "नवीन",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = notif.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = notif.message,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "प्रेषक: ${notif.senderName} • ${GradeCatalog.classDisplay(notif.grade, notif.division)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showCreateHomeworkDialog) {
        CreateHomeworkDialog(
            defaultGrade = selectedGrade,
            defaultDivision = selectedDivision,
            isBusy = isBusy,
            onDismiss = { showCreateHomeworkDialog = false },
            onSubmit = { grade, div, subject, title, desc, due ->
                onCreateHomework(grade, div, subject, title, desc, due) {
                    showCreateHomeworkDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateHomeworkDialog(
    defaultGrade: Int,
    defaultDivision: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        grade: Int,
        division: String,
        subject: String,
        title: String,
        description: String,
        dueDate: String
    ) -> Unit
) {
    var grade by remember { mutableIntStateOf(defaultGrade) }
    var division by remember { mutableStateOf(defaultDivision) }
    var subject by remember { mutableStateOf(GradeCatalog.subjects.first()) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("उद्या सकाळी ०९:००") }
    var subjectExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("नवीन गृहपाठ द्या") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "गृहपाठ जतन करताच वर्गातील विद्यार्थ्यांना तत्काळ नोटिफिकेशन पाठवले जाईल.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ClassGradeSelectorBar(
                    selectedGrade = grade,
                    selectedDivision = division,
                    onGradeSelected = { grade = it },
                    onDivisionSelected = { division = it }
                )
                ExposedDropdownMenuBox(
                    expanded = subjectExpanded,
                    onExpandedChange = { subjectExpanded = !subjectExpanded }
                ) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("विषय") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("homework_subject_input")
                    )
                    ExposedDropdownMenu(
                        expanded = subjectExpanded,
                        onDismissRequest = { subjectExpanded = false }
                    ) {
                        GradeCatalog.subjects.forEach { subj ->
                            DropdownMenuItem(
                                text = { Text(subj) },
                                onClick = {
                                    subject = subj
                                    subjectExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("गृहपाठ शीर्षक") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("homework_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("गृहपाठ तपशील / सूचना") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("homework_description_input")
                )
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text("जमा करण्याची तारीख") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("homework_due_date_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(grade, division, subject, title, description, dueDate) },
                enabled = !isBusy && title.trim().length >= 2 && description.isNotBlank() && dueDate.isNotBlank(),
                modifier = Modifier.testTag("submit_homework_button")
            ) {
                Text("पोस्ट करा व पाठवा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("रद्द करा")
            }
        }
    )
}
