package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SchoolRepository
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.Homework
import com.example.model.NotificationType
import com.example.model.ParentNotification
import com.example.model.Student
import com.example.model.Teacher
import com.example.model.TimetableSlot
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CancellationException

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class LocalPushNotification(val id: Int, val title: String, val body: String) : UiEvent
}

class SchoolViewModel(
    private val repository: SchoolRepository,
    val currentUserId: String
) : ViewModel() {

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _linkedTeacher = MutableStateFlow<Teacher?>(null)
    val linkedTeacher: StateFlow<Teacher?> = _linkedTeacher.asStateFlow()

    private val _activeRole = MutableStateFlow(UserRole.TEACHER)
    val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    private val _adminUnlocked = MutableStateFlow(false)
    val adminUnlocked: StateFlow<Boolean> = _adminUnlocked.asStateFlow()

    private val _selectedGrade = MutableStateFlow(5)
    val selectedGrade: StateFlow<Int> = _selectedGrade.asStateFlow()

    private val _selectedDivision = MutableStateFlow("अ")
    val selectedDivision: StateFlow<String> = _selectedDivision.asStateFlow()

    private val _selectedDateKey = MutableStateFlow(todayDateKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var initialNotificationsLoaded = false
    private val seenNotificationIds = mutableSetOf<String>()

    val teachersState: StateFlow<UiState<List<Teacher>>> =
        repository.observeTeachers().asUiState("शिक्षक यादी लोड करताना त्रुटी आली.")

    val studentsState: StateFlow<UiState<List<Student>>> =
        repository.observeStudents().asUiState("विद्यार्थी यादी लोड करताना त्रुटी आली.")

    val timetableState: StateFlow<UiState<List<TimetableSlot>>> =
        repository.observeTimetable().asUiState("वेळापत्रक लोड करताना त्रुटी आली.")

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        repository.observeAttendance().asUiState("उपस्थिती नोंदी लोड करताना त्रुटी आली.")

    val homeworksState: StateFlow<UiState<List<Homework>>> =
        repository.observeHomeworks().asUiState("गृहपाठ लोड करताना त्रुटी आली.")

    val notificationsState: StateFlow<UiState<List<ParentNotification>>> =
        repository.observeNotifications().asUiState("सूचना लोड करताना त्रुटी आली.")

    init {
        viewModelScope.launch {
            repository.ensureUserProfileAndClaimTeacher().onSuccess { (profile, teacher) ->
                _userProfile.value = profile
                _linkedTeacher.value = teacher
                val role = UserRole.entries.firstOrNull { it.name == profile.preferredRole } ?: UserRole.TEACHER
                _activeRole.value = if (role == UserRole.ADMIN) UserRole.TEACHER else role
            }
        }

        // Watch incoming notifications in real time and emit immediate local notification for new homework/absent alerts
        viewModelScope.launch {
            notificationsState.collect { state ->
                if (state is UiState.Success) {
                    val list = state.data
                    if (!initialNotificationsLoaded) {
                        seenNotificationIds.addAll(list.map { it.id })
                        initialNotificationsLoaded = true
                    } else {
                        list.filter { it.id.isNotBlank() && it.id !in seenNotificationIds }
                            .forEach { notif ->
                                seenNotificationIds.add(notif.id)
                                if (notif.type == NotificationType.HOMEWORK.name ||
                                    notif.type == NotificationType.ABSENT_ALERT.name
                                ) {
                                    _events.tryEmit(
                                        UiEvent.LocalPushNotification(
                                            id = notif.id.hashCode(),
                                            title = notif.title,
                                            body = notif.message
                                        )
                                    )
                                }
                            }
                    }
                }
            }
        }
    }

    private fun <T> Flow<List<T>>.asUiState(fallbackError: String): StateFlow<UiState<List<T>>> =
        map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun selectGrade(grade: Int) {
        _selectedGrade.value = grade.coerceIn(1, 12)
    }

    fun selectDivision(division: String) {
        _selectedDivision.value = division
    }

    fun selectDateKey(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun switchRole(role: UserRole) {
        _activeRole.value = role
        viewModelScope.launch {
            repository.updatePreferredRole(role)
        }
    }

    fun unlockAdmin(password: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.verifyAndUnlockAdmin(password)
            _isBusy.value = false
            result.onSuccess {
                _adminUnlocked.value = true
                _events.tryEmit(UiEvent.Message("ऍडमिन पॅनेल यशस्वीरित्या उघडले!"))
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "पासवर्ड पडताळणी अयशस्वी झाली.")
            }
        }
    }

    fun lockAdmin() {
        _adminUnlocked.value = false
    }

    fun changeAdminPassword(
        currentPassword: String,
        newPassword: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.changeAdminPassword(currentPassword, newPassword)
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("अॅडमिन पासवर्ड यशस्वीरित्या बदलला!"))
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "पासवर्ड बदलताना त्रुटी आली.")
            }
        }
    }

    private fun currentTeacherEmails(): List<String> =
        (teachersState.value as? UiState.Success)?.data
            ?.filter { it.active }
            ?.map { it.email }
            ?: emptyList()

    private fun currentStudents(): List<Student> =
        (studentsState.value as? UiState.Success)?.data ?: emptyList()

    fun saveTeacher(
        existingId: String?,
        name: String,
        email: String,
        phone: String,
        subject: String,
        teacherCode: String,
        assignedClasses: List<String>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveTeacher(
                existingId = existingId,
                name = name,
                email = email,
                phone = phone,
                subject = subject,
                teacherCode = teacherCode,
                assignedClasses = assignedClasses
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("शिक्षकाची नोंद जतन केली!"))
                onDone()
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "शिक्षक नोंद जतन करताना त्रुटी आली."))
            }
        }
    }

    fun toggleTeacherActive(teacher: Teacher) {
        viewModelScope.launch {
            repository.toggleTeacherActive(teacher).onSuccess {
                val label = if (teacher.active) "निष्क्रिय" else "सक्रिय"
                _events.tryEmit(UiEvent.Message("${teacher.name} यांना $label केले."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("स्थिती बदलताना त्रुटी आली."))
            }
        }
    }

    fun deleteTeacher(teacherId: String) {
        viewModelScope.launch {
            repository.deleteTeacher(teacherId).onSuccess {
                _events.tryEmit(UiEvent.Message("शिक्षकाची नोंद हटवली."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("नोंद हटवताना त्रुटी आली."))
            }
        }
    }

    fun saveStudent(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveStudent(
                existingId = existingId,
                name = name,
                rollNumber = rollNumber,
                grade = grade,
                division = division,
                studentCode = studentCode,
                parentName = parentName,
                parentPhone = parentPhone,
                parentEmail = parentEmail,
                teacherEmails = currentTeacherEmails()
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("विद्यार्थ्याची नोंद जतन केली!"))
                onDone()
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "विद्यार्थी नोंद जतन करताना त्रुटी आली."))
            }
        }
    }

    fun deleteStudent(studentId: String) {
        viewModelScope.launch {
            repository.deleteStudent(studentId).onSuccess {
                _events.tryEmit(UiEvent.Message("विद्यार्थ्याची नोंद हटवली."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("विद्यार्थी हटवताना त्रुटी आली."))
            }
        }
    }

    fun saveTimetableSlot(
        existingId: String?,
        grade: Int,
        division: String,
        dayOfWeek: Int,
        periodNumber: Int,
        timeSlot: String,
        subject: String,
        room: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val classParents = currentStudents()
                .filter { it.grade == grade && it.division == division }
                .map { it.parentEmail }
            val result = repository.saveTimetableSlot(
                existingId = existingId,
                grade = grade,
                division = division,
                dayOfWeek = dayOfWeek,
                periodNumber = periodNumber,
                timeSlot = timeSlot,
                subject = subject,
                room = room,
                teacherNameOverride = _linkedTeacher.value?.name ?: _userProfile.value?.displayName,
                classParentEmails = classParents,
                teacherEmails = currentTeacherEmails()
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("वेळापत्रक तासिका जतन केली!"))
                onDone()
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "वेळापत्रक जतन करताना त्रुटी आली."))
            }
        }
    }

    fun deleteTimetableSlot(slotId: String) {
        viewModelScope.launch {
            repository.deleteTimetableSlot(slotId).onSuccess {
                _events.tryEmit(UiEvent.Message("तासिका वेळापत्रकातून काढली."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("तासिका काढताना त्रुटी आली."))
            }
        }
    }

    fun markAttendance(student: Student, status: AttendanceStatus) {
        viewModelScope.launch {
            val teacherName = _linkedTeacher.value?.name ?: _userProfile.value?.displayName ?: "शिक्षक"
            repository.markAttendance(
                student = student,
                dateKey = _selectedDateKey.value,
                status = status,
                markedByName = teacherName,
                teacherEmails = currentTeacherEmails()
            ).onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "उपस्थिती नोंदवताना त्रुटी आली."))
            }
        }
    }

    fun sendOneClickAbsentAlert(student: Student) {
        viewModelScope.launch {
            _isBusy.value = true
            val senderName = _linkedTeacher.value?.name ?: _userProfile.value?.displayName ?: "शिक्षक"
            val result = repository.sendOneClickAbsentAlert(
                student = student,
                dateKey = _selectedDateKey.value,
                senderName = senderName,
                teacherEmails = currentTeacherEmails()
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("${student.name} च्या पालकांना अनुपस्थिती संदेश पाठवला!"))
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "संदेश पाठवताना त्रुटी आली."))
            }
        }
    }

    fun sendBulkAbsentAlerts(absentStudents: List<Student>) {
        if (absentStudents.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val senderName = _linkedTeacher.value?.name ?: _userProfile.value?.displayName ?: "शिक्षक"
            var successCount = 0
            absentStudents.forEach { student ->
                repository.sendOneClickAbsentAlert(
                    student = student,
                    dateKey = _selectedDateKey.value,
                    senderName = senderName,
                    teacherEmails = currentTeacherEmails()
                ).onSuccess { successCount++ }
            }
            _isBusy.value = false
            _events.tryEmit(UiEvent.Message("$successCount अनुपस्थित विद्यार्थ्यांच्या पालकांना संदेश पाठवला!"))
        }
    }

    fun createHomework(
        grade: Int,
        division: String,
        subject: String,
        title: String,
        description: String,
        dueDate: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val classStudents = currentStudents().filter { it.grade == grade && it.division == division }
            val teacherName = _linkedTeacher.value?.name ?: _userProfile.value?.displayName ?: "शिक्षक"
            val result = repository.createHomeworkAndNotify(
                grade = grade,
                division = division,
                subject = subject,
                title = title,
                description = description,
                dueDate = dueDate,
                teacherName = teacherName,
                classStudents = classStudents,
                teacherEmails = currentTeacherEmails()
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("गृहपाठ पोस्ट केला आणि विद्यार्थ्यांना नोटिफिकेशन पाठवले!"))
                onDone()
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "गृहपाठ जतन करताना त्रुटी आली."))
            }
        }
    }

    fun deleteHomework(homeworkId: String) {
        viewModelScope.launch {
            repository.deleteHomework(homeworkId).onSuccess {
                _events.tryEmit(UiEvent.Message("गृहपाठ हटवला."))
            }.onFailure {
                _events.tryEmit(UiEvent.Message("गृहपाठ हटवताना त्रुटी आली."))
            }
        }
    }

    fun sendSchoolNotice(
        grade: Int,
        division: String,
        title: String,
        message: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val audience = if (grade == 0) {
                currentStudents().map { it.parentEmail } + currentTeacherEmails()
            } else {
                currentStudents().filter { it.grade == grade && it.division == division }
                    .map { it.parentEmail } + currentTeacherEmails()
            }
            val senderName = _linkedTeacher.value?.name ?: _userProfile.value?.displayName ?: "शाळा प्रशासन"
            val result = repository.sendSchoolNotice(
                grade = grade,
                division = division,
                title = title,
                message = message,
                senderName = senderName,
                audienceEmails = audience
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(UiEvent.Message("शाळा सूचना सर्व पालकांना पाठवली!"))
                onDone()
            }.onFailure { err ->
                _events.tryEmit(UiEvent.Message(err.message ?: "सूचना पाठवताना त्रुटी आली."))
            }
        }
    }

    fun markNotificationRead(notification: ParentNotification) {
        viewModelScope.launch {
            repository.markNotificationRead(notification)
        }
    }

    fun setupSampleRecords() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.setupSampleSchoolRecords()
                .onSuccess {
                    _events.tryEmit(UiEvent.Message("नमुना शिक्षक व विद्यार्थी नोंदी (इयत्ता १ ते १२) जोडल्या!"))
                }
                .onFailure { err ->
                    _events.tryEmit(UiEvent.Message(err.message ?: "डेटा जोडताना त्रुटी आली."))
                }
            _isBusy.value = false
        }
    }

    companion object {
        private const val TAG = "SchoolVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
