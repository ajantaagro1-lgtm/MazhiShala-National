package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val marathiLabel: String, val subtitle: String) {
    TEACHER("शिक्षक", "वेळापत्रक, उपस्थिती व गृहपाठ डॅशबोर्ड"),
    PARENT("पालक / विद्यार्थी", "गृहपाठ व उपस्थिती नोटिफिकेशन"),
    ADMIN("ऍडमिन / प्रवेश", "शिक्षक व विद्यार्थी संपूर्ण नियंत्रण")
}

enum class AttendanceStatus(val marathiLabel: String) {
    PRESENT("उपस्थित"),
    ABSENT("अनुपस्थित"),
    LATE("उशीरा");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class NotificationType(val marathiLabel: String) {
    ABSENT_ALERT("अनुपस्थिती सूचना"),
    HOMEWORK("नवीन गृहपाठ"),
    SCHOOL_NOTICE("शाळा सूचना");

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: SCHOOL_NOTICE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredRole: String = UserRole.TEACHER.name,
    val linkedTeacherId: String? = null,
    val linkedStudentCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Teacher(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val subject: String = "",
    val teacherCode: String = "",
    val assignedClasses: List<String> = emptyList(),
    val active: Boolean = true,
    val claimedUid: String? = null,
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val rollNumber: Int = 1,
    val grade: Int = 1,
    val division: String = "अ",
    val classKey: String = "1-अ",
    val studentCode: String = "",
    val parentName: String = "",
    val parentPhone: String = "",
    val parentEmail: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimetableSlot(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val teacherUid: String = "",
    val teacherName: String = "",
    val teacherEmail: String = "",
    val grade: Int = 1,
    val division: String = "अ",
    val classKey: String = "1-अ",
    val dayOfWeek: Int = 1,
    val dayLabel: String = "सोमवार",
    val periodNumber: Int = 1,
    val timeSlot: String = "०९:०० - ०९:४५",
    val subject: String = "",
    val room: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val rollNumber: Int = 1,
    val grade: Int = 1,
    val division: String = "अ",
    val classKey: String = "1-अ",
    val dateKey: String = "",
    val status: String = AttendanceStatus.PRESENT.name,
    val markedByUid: String = "",
    val markedByName: String = "",
    val parentNotified: Boolean = false,
    val parentPhone: String = "",
    val parentEmail: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Homework(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val teacherUid: String = "",
    val teacherName: String = "",
    val grade: Int = 1,
    val division: String = "अ",
    val classKey: String = "1-अ",
    val subject: String = "",
    val title: String = "",
    val description: String = "",
    val dueDate: String = "",
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ParentNotification(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = NotificationType.SCHOOL_NOTICE.name,
    val title: String = "",
    val message: String = "",
    val grade: Int = 0,
    val division: String = "",
    val classKey: String = "",
    val studentId: String? = null,
    val studentName: String? = null,
    val parentPhone: String? = null,
    val readByUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val allowedEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object GradeCatalog {
    val grades: List<Int> = (1..12).toList()
    val divisions: List<String> = listOf("अ", "ब", "क")

    val daysOfWeek: List<Pair<Int, String>> = listOf(
        1 to "सोमवार",
        2 to "मंगळवार",
        3 to "बुधवार",
        4 to "गुरुवार",
        5 to "शुक्रवार",
        6 to "शनिवार"
    )

    val defaultTimeSlots: List<String> = listOf(
        "०९:०० - ०९:४५",
        "०९:४५ - १०:३०",
        "१०:४५ - ११:३०",
        "११:३० - १२:१५",
        "०१:०० - ०१:४५",
        "०१:४५ - ०२:३०",
        "०२:३० - ०३:१५",
        "०३:१५ - ०४:००"
    )

    val subjects: List<String> = listOf(
        "मराठी",
        "हिंदी",
        "इंग्रजी",
        "गणित",
        "विज्ञान",
        "इतिहास व नागरिकशास्त्र",
        "भूगोल",
        "भौतिकशास्त्र",
        "रसायनशास्त्र",
        "जीवशास्त्र",
        "संगणक",
        "शारीरिक शिक्षण"
    )

    fun toMarathiNumber(num: Int): String {
        val marathiDigits = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
        return num.toString().map { ch ->
            if (ch in '0'..'9') marathiDigits[ch - '0'] else ch
        }.joinToString("")
    }

    fun gradeLabel(grade: Int): String = if (grade == 0) "संपूर्ण शाळा" else "इयत्ता ${toMarathiNumber(grade)} वी"

    fun classKey(grade: Int, division: String): String = "$grade-$division"

    fun classDisplay(grade: Int, division: String): String =
        if (grade == 0) "संपूर्ण शाळा" else "इयत्ता ${toMarathiNumber(grade)} वी ($division)"

    fun dayLabel(dayOfWeek: Int): String =
        daysOfWeek.firstOrNull { it.first == dayOfWeek }?.second ?: "सोमवार"
}
