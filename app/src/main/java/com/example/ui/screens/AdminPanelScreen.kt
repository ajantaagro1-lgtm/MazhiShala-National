package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ToggleOff
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.GradeCatalog
import com.example.model.Student
import com.example.model.Teacher
import com.example.model.UiState
import com.example.ui.components.AdminUnlockDialog
import com.example.ui.components.ChangeAdminPasswordDialog
import com.example.ui.components.ClassGradeSelectorBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingStateBox

@Composable
fun AdminPanelScreen(
    adminUnlocked: Boolean,
    isBusy: Boolean,
    teachersState: UiState<List<Teacher>>,
    studentsState: UiState<List<Student>>,
    onUnlockAdmin: (password: String, onError: (String) -> Unit) -> Unit,
    onLockAdmin: () -> Unit,
    onChangeAdminPassword: (current: String, next: String, onResult: (String?) -> Unit) -> Unit,
    onSaveTeacher: (
        existingId: String?,
        name: String,
        email: String,
        phone: String,
        subject: String,
        teacherCode: String,
        assignedClasses: List<String>,
        onDone: () -> Unit
    ) -> Unit,
    onToggleTeacherActive: (Teacher) -> Unit,
    onDeleteTeacher: (String) -> Unit,
    onSaveStudent: (
        existingId: String?,
        name: String,
        rollNumber: Int,
        grade: Int,
        division: String,
        studentCode: String,
        parentName: String,
        parentPhone: String,
        parentEmail: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteStudent: (String) -> Unit,
    onSendSchoolNotice: (grade: Int, division: String, title: String, message: String, onDone: () -> Unit) -> Unit,
    onSetupSampleRecords: () -> Unit
) {
    var showUnlockDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showNoticeDialog by remember { mutableStateOf(false) }
    var adminTab by remember { mutableIntStateOf(0) } // 0 = Teachers, 1 = Students (1-12)
    var editingTeacher by remember { mutableStateOf<Teacher?>(null) }
    var showTeacherDialog by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var showStudentDialog by remember { mutableStateOf(false) }
    var filterGrade by remember { mutableIntStateOf(0) } // 0 = All 1..12

    if (!adminUnlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "ऍडमिन लॉक",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Text(
                        text = "ऍडमिन व प्रवेश पॅनेल संरक्षित आहे",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "प्रत्येक शिक्षकासाठी स्वतंत्र लॉगिन नियोजन आणि इयत्ता १ ते १२ च्या विद्यार्थ्यांच्या नोंदी व्यवस्थापित करण्यासाठी ऍडमिन पासवर्ड टाका.\n(डिफॉल्ट पासवर्ड: 9784)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { showUnlockDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_admin_unlock_button")
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ऍडमिन पासवर्डने उघडा")
                    }
                }
            }
        }
    } else {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "ऍडमिन व प्रवेश पॅनेल",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = {
                                    showUnlockDialog = false
                                    onLockAdmin()
                                },
                                modifier = Modifier.testTag("lock_admin_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("लॉक करा")
                            }
                        }

                        // Admin Control Bar: Change Password, School Notice, Sample Setup
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showChangePasswordDialog = true },
                                modifier = Modifier.testTag("change_admin_password_button")
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("पासवर्ड बदला")
                            }
                            OutlinedButton(
                                onClick = { showNoticeDialog = true },
                                modifier = Modifier.testTag("broadcast_notice_button")
                            ) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("शाळा सूचना पाठवा")
                            }
                            OutlinedButton(
                                onClick = onSetupSampleRecords,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("setup_sample_school_button")
                            ) {
                                Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("नमुना डेटा भरा")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = adminTab == 0,
                                onClick = { adminTab = 0 },
                                label = { Text("शिक्षक लॉगिन व्यवस्थापन") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tab_teachers")
                            )
                            FilterChip(
                                selected = adminTab == 1,
                                onClick = { adminTab = 1 },
                                label = { Text("विद्यार्थी नोंदी (१ ते १२)") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_tab_students")
                            )
                        }
                    }
                }

                if (adminTab == 0) {
                    item {
                        Button(
                            onClick = {
                                editingTeacher = null
                                showTeacherDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_add_teacher_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("नवीन शिक्षक व स्वतंत्र लॉगिन जोडा")
                        }
                    }
                    when (teachersState) {
                        is UiState.Loading -> item { LoadingStateBox("शिक्षक यादी लोड होत आहे...") }
                        is UiState.Error -> item { ErrorStateCard(teachersState.message) }
                        is UiState.Success -> {
                            val teachers = teachersState.data
                            if (teachers.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = "अद्याप शिक्षक नोंदवलेले नाहीत",
                                        subtitle = "प्रत्येक शिक्षकाचा Google ईमेल आणि शिक्षक कोड जोडून स्वतंत्र लॉगिन तयार करा."
                                    )
                                }
                            } else {
                                items(teachers, key = { it.id }) { teacher ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_teacher_card_${teacher.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${teacher.name} (${teacher.teacherCode})",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "लॉगिन ईमेल: ${teacher.email}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Row {
                                                    IconButton(
                                                        onClick = { onToggleTeacherActive(teacher) },
                                                        modifier = Modifier.testTag("toggle_teacher_${teacher.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (teacher.active) Icons.Rounded.ToggleOn else Icons.Rounded.ToggleOff,
                                                            contentDescription = if (teacher.active) "सक्रिय" else "निष्क्रिय",
                                                            tint = if (teacher.active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(28.dp)
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            editingTeacher = teacher
                                                            showTeacherDialog = true
                                                        },
                                                        modifier = Modifier.testTag("edit_teacher_${teacher.id}")
                                                    ) {
                                                        Icon(Icons.Rounded.Edit, contentDescription = "संपादित करा")
                                                    }
                                                    IconButton(
                                                        onClick = { onDeleteTeacher(teacher.id) },
                                                        modifier = Modifier.testTag("delete_teacher_${teacher.id}")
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
                                                text = "विषय: ${teacher.subject} • फोन: ${teacher.phone.ifBlank { "-" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "नेमलेले वर्ग: ${teacher.assignedClasses.joinToString(", ").ifBlank { "सर्व वर्ग" }} • स्थिती: ${if (teacher.active) "सक्रिय" else "बंद"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    editingStudent = null
                                    showStudentDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_add_student_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("नवीन विद्यार्थी प्रवेश नोंदवा (इ. १ ते १२)")
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = filterGrade == 0,
                                    onClick = { filterGrade = 0 },
                                    label = { Text("सर्व इयत्ता") }
                                )
                                GradeCatalog.grades.forEach { g ->
                                    FilterChip(
                                        selected = filterGrade == g,
                                        onClick = { filterGrade = g },
                                        label = { Text("इ. ${GradeCatalog.toMarathiNumber(g)}") }
                                    )
                                }
                            }
                        }
                    }
                    when (studentsState) {
                        is UiState.Loading -> item { LoadingStateBox("विद्यार्थी नोंदी लोड होत आहेत...") }
                        is UiState.Error -> item { ErrorStateCard(studentsState.message) }
                        is UiState.Success -> {
                            val filtered = studentsState.data.filter {
                                filterGrade == 0 || it.grade == filterGrade
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = "विद्यार्थी नोंदी आढळल्या नाहीत",
                                        subtitle = "इयत्ता १ ली ते १२ वी पर्यंतच्या विद्यार्थ्यांची नोंदणी येथून करा."
                                    )
                                }
                            } else {
                                items(filtered, key = { it.id }) { student ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_student_card_${student.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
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
                                                    text = "${GradeCatalog.classDisplay(student.grade, student.division)} • कोड: ${student.studentCode}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "पालक: ${student.parentName} • ${student.parentPhone} • ${student.parentEmail}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        editingStudent = student
                                                        showStudentDialog = true
                                                    },
                                                    modifier = Modifier.testTag("edit_student_${student.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "संपादित करा")
                                                }
                                                IconButton(
                                                    onClick = { onDeleteStudent(student.id) },
                                                    modifier = Modifier.testTag("delete_student_${student.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = "हटवा",
                                                        tint = MaterialTheme.colorScheme.error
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

    if (showUnlockDialog && !adminUnlocked) {
        AdminUnlockDialog(
            isBusy = isBusy,
            onDismiss = { showUnlockDialog = false },
            onUnlock = { password, onError ->
                onUnlockAdmin(password) { err ->
                    onError(err)
                }
            }
        )
    }

    if (showChangePasswordDialog) {
        ChangeAdminPasswordDialog(
            isBusy = isBusy,
            onDismiss = { showChangePasswordDialog = false },
            onChangePassword = { cur, next, onError ->
                onChangeAdminPassword(cur, next) { err ->
                    if (err == null) {
                        showChangePasswordDialog = false
                    } else {
                        onError(err)
                    }
                }
            }
        )
    }

    if (showTeacherDialog) {
        TeacherEditorDialog(
            initial = editingTeacher,
            isBusy = isBusy,
            onDismiss = { showTeacherDialog = false },
            onSave = { name, email, phone, subject, code, classes ->
                onSaveTeacher(editingTeacher?.id, name, email, phone, subject, code, classes) {
                    showTeacherDialog = false
                }
            }
        )
    }

    if (showStudentDialog) {
        StudentEditorDialog(
            initial = editingStudent,
            isBusy = isBusy,
            onDismiss = { showStudentDialog = false },
            onSave = { name, roll, grade, div, code, pName, pPhone, pEmail ->
                onSaveStudent(editingStudent?.id, name, roll, grade, div, code, pName, pPhone, pEmail) {
                    showStudentDialog = false
                }
            }
        )
    }

    if (showNoticeDialog) {
        SchoolNoticeDialog(
            isBusy = isBusy,
            onDismiss = { showNoticeDialog = false },
            onSend = { grade, div, title, message ->
                onSendSchoolNotice(grade, div, title, message) {
                    showNoticeDialog = false
                }
            }
        )
    }
}

@Composable
private fun TeacherEditorDialog(
    initial: Teacher?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        email: String,
        phone: String,
        subject: String,
        code: String,
        classes: List<String>
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var subject by remember { mutableStateOf(initial?.subject ?: "मराठी") }
    var code by remember { mutableStateOf(initial?.teacherCode ?: "TCH101") }
    var classesCsv by remember {
        mutableStateOf(initial?.assignedClasses?.joinToString(", ") ?: "1-अ, 5-अ, 10-अ")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "नवीन शिक्षक जोडा" else "शिक्षक नोंद संपादित करा") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("शिक्षकाचे पूर्ण नाव") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("स्वतंत्र लॉगिन Google ईमेल") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("teacher_email_input")
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("शिक्षक कोड (उदा. TCH101)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_code_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("मुख्य विषय") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_subject_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("मोबाईल क्रमांक") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("teacher_phone_input")
                )
                OutlinedTextField(
                    value = classesCsv,
                    onValueChange = { classesCsv = it },
                    label = { Text("नेमलेले वर्ग (उदा. 1-अ, 5-अ, 12-अ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_classes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val classes = classesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(name, email, phone, subject, code, classes)
                },
                enabled = !isBusy && name.trim().length >= 2 && email.contains("@") && code.trim().length >= 2,
                modifier = Modifier.testTag("save_teacher_button")
            ) {
                Text("जतन करा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("रद्द करा") }
        }
    )
}

@Composable
private fun StudentEditorDialog(
    initial: Student?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        rollNumber: Int,
        grade: Int,
        division: String,
        studentCode: String,
        parentName: String,
        parentPhone: String,
        parentEmail: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var rollText by remember { mutableStateOf((initial?.rollNumber ?: 1).toString()) }
    var grade by remember { mutableIntStateOf(initial?.grade ?: 5) }
    var division by remember { mutableStateOf(initial?.division ?: "अ") }
    var studentCode by remember { mutableStateOf(initial?.studentCode ?: "") }
    var parentName by remember { mutableStateOf(initial?.parentName ?: "") }
    var parentPhone by remember { mutableStateOf(initial?.parentPhone ?: "") }
    var parentEmail by remember { mutableStateOf(initial?.parentEmail ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "नवीन विद्यार्थी प्रवेश" else "विद्यार्थी नोंद संपादित करा") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClassGradeSelectorBar(
                    selectedGrade = grade,
                    selectedDivision = division,
                    onGradeSelected = { grade = it },
                    onDivisionSelected = { division = it }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("विद्यार्थ्याचे पूर्ण नाव") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("student_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rollText,
                        onValueChange = { rollText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("हजेरी क्र.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("student_roll_input")
                    )
                    OutlinedTextField(
                        value = studentCode,
                        onValueChange = { studentCode = it },
                        label = { Text("प्रवेश कोड (ऐच्छिक)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f).testTag("student_code_input")
                    )
                }
                OutlinedTextField(
                    value = parentName,
                    onValueChange = { parentName = it },
                    label = { Text("पालकाचे नाव") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("parent_name_input")
                )
                OutlinedTextField(
                    value = parentPhone,
                    onValueChange = { parentPhone = it },
                    label = { Text("पालकाचा मोबाईल क्रमांक") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("parent_phone_input")
                )
                OutlinedTextField(
                    value = parentEmail,
                    onValueChange = { parentEmail = it },
                    label = { Text("पालकाचा Google ईमेल (नोटिफिकेशनसाठी)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("parent_email_input")
                )
            }
        },
        confirmButton = {
            val roll = rollText.toIntOrNull() ?: 0
            Button(
                onClick = {
                    onSave(name, roll, grade, division, studentCode, parentName, parentPhone, parentEmail)
                },
                enabled = !isBusy && name.trim().length >= 2 && roll in 1..9999 && parentName.isNotBlank(),
                modifier = Modifier.testTag("save_student_button")
            ) {
                Text("जतन करा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("रद्द करा") }
        }
    )
}

@Composable
private fun SchoolNoticeDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSend: (grade: Int, division: String, title: String, message: String) -> Unit
) {
    var grade by remember { mutableIntStateOf(0) } // 0 = All school
    var division by remember { mutableStateOf("अ") }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("पालकांना शाळा सूचना पाठवा") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = grade == 0,
                        onClick = { grade = 0 },
                        label = { Text("संपूर्ण शाळा") }
                    )
                    GradeCatalog.grades.forEach { g ->
                        FilterChip(
                            selected = grade == g,
                            onClick = { grade = g },
                            label = { Text("इ. ${GradeCatalog.toMarathiNumber(g)}") }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("सूचनेचे शीर्षक") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("notice_title_input")
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("संदेश") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("notice_message_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(grade, division, title, message) },
                enabled = !isBusy && title.trim().length >= 2 && message.trim().length >= 2,
                modifier = Modifier.testTag("send_notice_button")
            ) {
                Text("सूचना पाठवा")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("रद्द करा") }
        }
    )
}
