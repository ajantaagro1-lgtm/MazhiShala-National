package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.GradeCatalog
import com.example.model.Homework
import com.example.model.NotificationType
import com.example.model.ParentNotification
import com.example.model.Student
import com.example.model.Teacher
import com.example.model.TimetableSlot
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.CancellationException

class SchoolRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("पुढे जाण्यापूर्वी Google ने लॉगिन करणे आवश्यक आहे.")

    private fun currentEmailLower(): String =
        auth.currentUser?.email?.trim()?.lowercase() ?: ""

    private fun currentDisplayName(): String =
        auth.currentUser?.displayName?.trim()?.take(80)?.ifBlank { null }
            ?: currentEmailLower().substringBefore("@").ifBlank { "वापरकर्ता" }

    private fun buildAudienceLists(
        extraEmails: Collection<String> = emptyList(),
        extraUids: Collection<String> = emptyList(),
        maxEmails: Int = 50,
        maxUids: Int = 50
    ): Pair<List<String>, List<String>> {
        val uid = requireUserId()
        val email = currentEmailLower()
        val uids = buildSet {
            add(uid)
            addAll(extraUids.filter { it.isNotBlank() })
        }.take(maxUids)
        val emails = buildSet {
            add(SecurityUtils.BOOTSTRAP_ADMIN_EMAIL)
            if (email.isNotBlank()) add(email)
            extraEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.forEach { add(it) }
        }.take(maxEmails)
        return uids to emails
    }

    private fun <T> observeScopedCollection(
        collectionName: String,
        clazz: Class<T>,
        fallbackSort: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val email = currentEmailLower()
        val query = if (email.isNotBlank()) {
            db.collection(collectionName).whereArrayContains("allowedEmails", email)
        } else {
            db.collection(collectionName).whereArrayContains("memberUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        clazz,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    fallbackSort(items)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }

    fun observeTeachers(): Flow<List<Teacher>> =
        observeScopedCollection("teachers", Teacher::class.java) { list ->
            list.sortedBy { it.name }
        }

    fun observeStudents(): Flow<List<Student>> =
        observeScopedCollection("students", Student::class.java) { list ->
            list.sortedWith(compareBy<Student> { it.grade }.thenBy { it.division }.thenBy { it.rollNumber })
        }

    fun observeTimetable(): Flow<List<TimetableSlot>> =
        observeScopedCollection("timetables", TimetableSlot::class.java) { list ->
            list.sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.periodNumber })
        }

    fun observeAttendance(): Flow<List<AttendanceRecord>> =
        observeScopedCollection("attendance_records", AttendanceRecord::class.java) { list ->
            list.sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenBy { it.rollNumber })
        }

    fun observeHomeworks(): Flow<List<Homework>> =
        observeScopedCollection("homeworks", Homework::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeNotifications(): Flow<List<ParentNotification>> =
        observeScopedCollection("parent_notifications", ParentNotification::class.java) { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    suspend fun ensureUserProfileAndClaimTeacher(): Result<Pair<UserProfile, Teacher?>> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val safeUid = requireUserId()
            val email = currentEmailLower()
            val name = currentDisplayName().take(100)
            val userRef = db.collection("users").document(safeUid)
            val existingUserSnap = userRef.get().await()

            var matchedTeacher: Teacher? = null
            if (email.isNotBlank()) {
                val teacherMatches = db.collection("teachers")
                    .whereArrayContains("allowedEmails", email)
                    .get()
                    .await()
                    .toObjects(Teacher::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                matchedTeacher = teacherMatches.firstOrNull {
                    it.email.equals(email, ignoreCase = true) && it.active
                }
                if (matchedTeacher != null && matchedTeacher.id.isNotBlank()) {
                    val teacherAccRef = db.collection("teacher_accounts").document(safeUid)
                    if (!teacherAccRef.get().await().exists()) {
                        teacherAccRef.set(
                            mapOf(
                                "uid" to safeUid,
                                "teacherId" to matchedTeacher.id,
                                "email" to email,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    if (safeUid !in matchedTeacher.memberUids) {
                        val updatedMembers = (matchedTeacher.memberUids + safeUid).distinct().take(20)
                        db.collection("teachers").document(matchedTeacher.id).update(
                            mapOf(
                                "claimedUid" to safeUid,
                                "memberUids" to updatedMembers,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val profile: UserProfile
            if (existingUserSnap.exists()) {
                profile = existingUserSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(uid = safeUid, displayName = name, email = email)
            } else {
                val defaultRole = when {
                    matchedTeacher != null -> UserRole.TEACHER.name
                    email == SecurityUtils.BOOTSTRAP_ADMIN_EMAIL -> UserRole.ADMIN.name
                    else -> UserRole.TEACHER.name
                }
                val payload = mapOf(
                    "uid" to safeUid,
                    "displayName" to name,
                    "email" to email,
                    "preferredRole" to defaultRole,
                    "linkedTeacherId" to matchedTeacher?.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()
                profile = UserProfile(
                    id = safeUid,
                    uid = safeUid,
                    displayName = name,
                    email = email,
                    preferredRole = defaultRole,
                    linkedTeacherId = matchedTeacher?.id
                )
            }
            Result.success(profile to matchedTeacher)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredRole(role: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val safeUid = requireUserId()
            db.collection("users").document(safeUid).update(
                mapOf(
                    "preferredRole" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyAndUnlockAdmin(enteredPassword: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "admins/${uid ?: "unauthenticated"}"
        return try {
            val safeUid = requireUserId()
            val trimmed = enteredPassword.trim()
            require(trimmed.length >= 4) { "पासवर्ड किमान ४ अंकांचा असावा." }
            val pinHash = SecurityUtils.sha256Hex(trimmed)
            val email = currentEmailLower()
            val name = currentDisplayName().take(100)
            val pinConfigRef = db.collection("school_config").document("admin_pin")
            val adminRef = db.collection("admins").document(safeUid)

            // If bootstrap admin or already admin, check existing admin_pin if present
            val isBootstrap = email == SecurityUtils.BOOTSTRAP_ADMIN_EMAIL
            val adminSnap = try { adminRef.get().await() } catch (_: Exception) { null }
            val pinSnap = if (isBootstrap || adminSnap?.exists() == true) {
                try { pinConfigRef.get().await() } catch (_: Exception) { null }
            } else null

            if (pinSnap != null && pinSnap.exists()) {
                val storedHash = pinSnap.getString("pinHash") ?: ""
                if (storedHash.isNotEmpty() && storedHash != pinHash) {
                    return Result.failure(IllegalArgumentException("अॅडमिन पासवर्ड चुकीचा आहे."))
                }
            }

            if (adminSnap == null || !adminSnap.exists()) {
                adminRef.set(
                    mapOf(
                        "uid" to safeUid,
                        "email" to email,
                        "displayName" to name,
                        "pinHash" to pinHash,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                adminRef.update(
                    mapOf(
                        "pinHash" to pinHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Initialize admin_pin on first-ever admin unlock
            val postPinSnap = try { pinConfigRef.get().await() } catch (_: Exception) { null }
            if (postPinSnap == null || !postPinSnap.exists()) {
                if (trimmed != SecurityUtils.DEFAULT_ADMIN_PASSWORD) {
                    return Result.failure(IllegalArgumentException("प्रथम लॉगिनसाठी डिफॉल्ट पासवर्ड 9784 वापरा."))
                }
                pinConfigRef.set(
                    mapOf(
                        "configType" to "PIN",
                        "pinHash" to pinHash,
                        "updatedByUid" to safeUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val msg = if (e.message?.contains("PERMISSION_DENIED") == true) {
                "अॅडमिन पासवर्ड चुकीचा आहे."
            } else {
                e.localizedMessage ?: "अॅडमिन पडताळणी अयशस्वी झाली."
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun changeAdminPassword(currentPassword: String, newPassword: String): Result<Unit> {
        val path = "school_config/admin_pin"
        return try {
            val safeUid = requireUserId()
            val curTrim = currentPassword.trim()
            val newTrim = newPassword.trim()
            require(newTrim.length >= 4 && newTrim.length <= 32) {
                "नवीन पासवर्ड ४ ते ३२ अक्षरे/अंकांचा असावा."
            }
            val pinConfigRef = db.collection("school_config").document("admin_pin")
            val snap = pinConfigRef.get().await()
            val currentHash = SecurityUtils.sha256Hex(curTrim)
            if (snap.exists()) {
                val stored = snap.getString("pinHash") ?: ""
                if (stored.isNotEmpty() && stored != currentHash) {
                    return Result.failure(IllegalArgumentException("सध्याचा पासवर्ड चुकीचा आहे."))
                }
            } else if (curTrim != SecurityUtils.DEFAULT_ADMIN_PASSWORD) {
                return Result.failure(IllegalArgumentException("सध्याचा पासवर्ड चुकीचा आहे."))
            }

            val newHash = SecurityUtils.sha256Hex(newTrim)
            if (snap.exists()) {
                pinConfigRef.update(
                    mapOf(
                        "pinHash" to newHash,
                        "updatedByUid" to safeUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                pinConfigRef.set(
                    mapOf(
                        "configType" to "PIN",
                        "pinHash" to newHash,
                        "updatedByUid" to safeUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.collection("admins").document(safeUid).update(
                mapOf(
                    "pinHash" to newHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveTeacher(
        existingId: String?,
        name: String,
        email: String,
        phone: String,
        subject: String,
        teacherCode: String,
        assignedClasses: List<String>,
        active: Boolean = true
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "tch_${System.currentTimeMillis()}"
        val path = "teachers/$docId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phone.trim()
            val cleanSubject = subject.trim()
            val cleanCode = teacherCode.trim().uppercase()
            require(cleanName.length in 2..100) { "शिक्षकाचे नाव किमान २ अक्षरांचे असावे." }
            require(cleanEmail.length in 3..150 && cleanEmail.contains("@")) { "वैध ईमेल पत्ता प्रविष्ट करा." }
            require(cleanSubject.isNotBlank()) { "विषय प्रविष्ट करा." }
            require(cleanCode.length in 2..30) { "शिक्षक कोड किमान २ अक्षरांचा असावा." }

            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = listOf(cleanEmail),
                maxEmails = 20,
                maxUids = 20
            )
            val docRef = db.collection("teachers").document(docId)
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "name" to cleanName,
                        "email" to cleanEmail,
                        "phone" to cleanPhone.take(20),
                        "subject" to cleanSubject.take(80),
                        "teacherCode" to cleanCode,
                        "assignedClasses" to assignedClasses.take(24),
                        "active" to active,
                        "memberUids" to memberUids,
                        "allowedEmails" to allowedEmails,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "email" to cleanEmail,
                        "phone" to cleanPhone.take(20),
                        "subject" to cleanSubject.take(80),
                        "teacherCode" to cleanCode,
                        "assignedClasses" to assignedClasses.take(24),
                        "active" to active,
                        "allowedEmails" to allowedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTeacherActive(teacher: Teacher): Result<Unit> {
        val path = "teachers/${teacher.id}"
        return try {
            requireUserId()
            require(teacher.id.isNotBlank())
            db.collection("teachers").document(teacher.id).update(
                mapOf(
                    "active" to !teacher.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeacher(teacherId: String): Result<Unit> {
        val path = "teachers/$teacherId"
        return try {
            requireUserId()
            require(teacherId.isNotBlank())
            db.collection("teachers").document(teacherId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudent(
        existingId: String?,
        name: String,
        rollNumber: Int,
        grade: Int,
        division: String,
        studentCode: String,
        parentName: String,
        parentPhone: String,
        parentEmail: String,
        teacherEmails: List<String> = emptyList()
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "stu_${System.currentTimeMillis()}"
        val path = "students/$docId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanDiv = division.trim().ifBlank { "अ" }
            val cleanParentName = parentName.trim().ifBlank { "पालक" }
            val cleanParentPhone = parentPhone.trim().take(20)
            val cleanParentEmail = parentEmail.trim().lowercase().take(150)
            val cleanCode = studentCode.trim().uppercase().ifBlank { "MS${grade}${rollNumber}" }
            require(cleanName.length in 2..100) { "विद्यार्थ्याचे नाव किमान २ अक्षरांचे असावे." }
            require(grade in 1..12) { "इयत्ता १ ते १२ मधील असावी." }
            require(rollNumber in 1..9999) { "हजेरी क्रमांक १ ते ९९९९ मधील असावा." }

            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = teacherEmails + listOf(cleanParentEmail),
                maxEmails = 30,
                maxUids = 30
            )
            val classKey = GradeCatalog.classKey(grade, cleanDiv)
            val docRef = db.collection("students").document(docId)
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "name" to cleanName,
                        "rollNumber" to rollNumber,
                        "grade" to grade,
                        "division" to cleanDiv,
                        "classKey" to classKey,
                        "studentCode" to cleanCode.take(30),
                        "parentName" to cleanParentName.take(100),
                        "parentPhone" to cleanParentPhone,
                        "parentEmail" to cleanParentEmail,
                        "memberUids" to memberUids,
                        "allowedEmails" to allowedEmails,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "rollNumber" to rollNumber,
                        "grade" to grade,
                        "division" to cleanDiv,
                        "classKey" to classKey,
                        "studentCode" to cleanCode.take(30),
                        "parentName" to cleanParentName.take(100),
                        "parentPhone" to cleanParentPhone,
                        "parentEmail" to cleanParentEmail,
                        "allowedEmails" to allowedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(studentId: String): Result<Unit> {
        val path = "students/$studentId"
        return try {
            requireUserId()
            require(studentId.isNotBlank())
            db.collection("students").document(studentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveTimetableSlot(
        existingId: String?,
        grade: Int,
        division: String,
        dayOfWeek: Int,
        periodNumber: Int,
        timeSlot: String,
        subject: String,
        room: String,
        teacherNameOverride: String? = null,
        classParentEmails: List<String> = emptyList(),
        teacherEmails: List<String> = emptyList()
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "tt_${System.currentTimeMillis()}"
        val path = "timetables/$docId"
        return try {
            val uid = requireUserId()
            val email = currentEmailLower()
            val teacherName = (teacherNameOverride ?: currentDisplayName()).trim().take(100).ifBlank { "शिक्षक" }
            val cleanDiv = division.trim().ifBlank { "अ" }
            val cleanSubject = subject.trim().take(80)
            val cleanTime = timeSlot.trim().take(40)
            val cleanRoom = room.trim().take(40)
            require(grade in 1..12) { "इयत्ता १ ते १२ मधील निवडा." }
            require(dayOfWeek in 1..6) { "सोमवार ते शनिवार मधील वार निवडा." }
            require(periodNumber in 1..10) { "तासिका १ ते १० मधील निवडा." }
            require(cleanSubject.isNotBlank()) { "विषयाचे नाव आवश्यक आहे." }
            require(cleanTime.length >= 3) { "वेळ प्रविष्ट करा." }

            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = classParentEmails + teacherEmails,
                maxEmails = 50,
                maxUids = 50
            )
            val classKey = GradeCatalog.classKey(grade, cleanDiv)
            val dayLabel = GradeCatalog.dayLabel(dayOfWeek)
            val docRef = db.collection("timetables").document(docId)
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "teacherUid" to uid,
                        "teacherName" to teacherName,
                        "teacherEmail" to email,
                        "grade" to grade,
                        "division" to cleanDiv,
                        "classKey" to classKey,
                        "dayOfWeek" to dayOfWeek,
                        "dayLabel" to dayLabel,
                        "periodNumber" to periodNumber,
                        "timeSlot" to cleanTime,
                        "subject" to cleanSubject,
                        "room" to cleanRoom,
                        "memberUids" to memberUids,
                        "allowedEmails" to allowedEmails,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "teacherName" to teacherName,
                        "grade" to grade,
                        "division" to cleanDiv,
                        "classKey" to classKey,
                        "dayOfWeek" to dayOfWeek,
                        "dayLabel" to dayLabel,
                        "periodNumber" to periodNumber,
                        "timeSlot" to cleanTime,
                        "subject" to cleanSubject,
                        "room" to cleanRoom,
                        "allowedEmails" to allowedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTimetableSlot(slotId: String): Result<Unit> {
        val path = "timetables/$slotId"
        return try {
            requireUserId()
            require(slotId.isNotBlank())
            db.collection("timetables").document(slotId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markAttendance(
        student: Student,
        dateKey: String,
        status: AttendanceStatus,
        markedByName: String,
        teacherEmails: List<String> = emptyList()
    ): Result<Unit> {
        val safeDate = SecurityUtils.sanitizeId(dateKey)
        val safeStudentId = SecurityUtils.sanitizeId(student.id)
        val recordId = "att_${safeDate}_$safeStudentId"
        val path = "attendance_records/$recordId"
        return try {
            val uid = requireUserId()
            val cleanDate = dateKey.trim()
            require(cleanDate.length in 8..15) { "तारीख अवैध आहे." }
            require(student.id.isNotBlank()) { "विद्यार्थी आयडी आवश्यक आहे." }

            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = teacherEmails + listOf(student.parentEmail) + student.allowedEmails,
                extraUids = student.memberUids,
                maxEmails = 30,
                maxUids = 30
            )
            val docRef = db.collection("attendance_records").document(recordId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "status" to status.name,
                        "markedByUid" to uid,
                        "markedByName" to markedByName.trim().take(100).ifBlank { currentDisplayName() },
                        "parentNotified" to if (status != AttendanceStatus.ABSENT) false else (existing.getBoolean("parentNotified") ?: false),
                        "allowedEmails" to allowedEmails,
                        "memberUids" to memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "studentId" to student.id,
                        "studentName" to student.name,
                        "rollNumber" to student.rollNumber,
                        "grade" to student.grade,
                        "division" to student.division,
                        "classKey" to student.classKey,
                        "dateKey" to cleanDate,
                        "status" to status.name,
                        "markedByUid" to uid,
                        "markedByName" to markedByName.trim().take(100).ifBlank { currentDisplayName() },
                        "parentNotified" to false,
                        "parentPhone" to student.parentPhone,
                        "parentEmail" to student.parentEmail,
                        "memberUids" to memberUids,
                        "allowedEmails" to allowedEmails,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendOneClickAbsentAlert(
        student: Student,
        dateKey: String,
        senderName: String,
        teacherEmails: List<String> = emptyList()
    ): Result<Unit> {
        val notifId = "abs_${SecurityUtils.sanitizeId(dateKey)}_${SecurityUtils.sanitizeId(student.id)}_${System.currentTimeMillis()}"
        val notifPath = "parent_notifications/$notifId"
        return try {
            val uid = requireUserId()
            val cleanSender = senderName.trim().take(100).ifBlank { currentDisplayName() }
            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = teacherEmails + listOf(student.parentEmail) + student.allowedEmails,
                extraUids = student.memberUids,
                maxEmails = 50,
                maxUids = 50
            )
            val title = "अनुपस्थिती सूचना • ${GradeCatalog.classDisplay(student.grade, student.division)}"
            val message = "प्रिय ${student.parentName}, आपला पाल्य ${student.name} (ह.क्र. ${GradeCatalog.toMarathiNumber(student.rollNumber)}) आज दि. $dateKey रोजी शाळेत अनुपस्थित आहे. कृपया नोंद घ्यावी. - माझीशाळा नॅशनल"

            db.collection("parent_notifications").document(notifId).set(
                mapOf(
                    "ownerUid" to uid,
                    "senderUid" to uid,
                    "senderName" to cleanSender,
                    "type" to NotificationType.ABSENT_ALERT.name,
                    "title" to title.take(150),
                    "message" to message.take(1000),
                    "grade" to student.grade,
                    "division" to student.division,
                    "classKey" to student.classKey,
                    "studentId" to student.id,
                    "studentName" to student.name,
                    "parentPhone" to student.parentPhone,
                    "readByUids" to emptyList<String>(),
                    "memberUids" to memberUids,
                    "allowedEmails" to allowedEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()

            val recordId = "att_${SecurityUtils.sanitizeId(dateKey)}_${SecurityUtils.sanitizeId(student.id)}"
            val attRef = db.collection("attendance_records").document(recordId)
            if (attRef.get().await().exists()) {
                attRef.update(
                    mapOf(
                        "parentNotified" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, notifPath)
            Result.failure(e)
        }
    }

    suspend fun createHomeworkAndNotify(
        grade: Int,
        division: String,
        subject: String,
        title: String,
        description: String,
        dueDate: String,
        teacherName: String,
        classStudents: List<Student>,
        teacherEmails: List<String> = emptyList()
    ): Result<Unit> {
        val hwId = "hw_${System.currentTimeMillis()}"
        val notifId = "hwn_${System.currentTimeMillis()}"
        val hwPath = "homeworks/$hwId"
        return try {
            val uid = requireUserId()
            val cleanDiv = division.trim().ifBlank { "अ" }
            val cleanSubject = subject.trim().take(80)
            val cleanTitle = title.trim().take(150)
            val cleanDesc = description.trim().take(1000)
            val cleanDue = dueDate.trim().take(40)
            val cleanTeacher = teacherName.trim().take(100).ifBlank { currentDisplayName() }
            require(grade in 1..12) { "इयत्ता १ ते १२ मधील निवडा." }
            require(cleanSubject.isNotBlank()) { "विषय निवडा." }
            require(cleanTitle.length >= 2) { "गृहपाठाचे शीर्षक किमान २ अक्षरांचे असावे." }
            require(cleanDesc.isNotBlank()) { "गृहपाठाचे वर्णन प्रविष्ट करा." }
            require(cleanDue.length >= 2) { "जमा करण्याची तारीख प्रविष्ट करा." }

            val parentEmails = classStudents.map { it.parentEmail } + classStudents.flatMap { it.allowedEmails }
            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = parentEmails + teacherEmails,
                maxEmails = 50,
                maxUids = 50
            )
            val classKey = GradeCatalog.classKey(grade, cleanDiv)

            db.collection("homeworks").document(hwId).set(
                mapOf(
                    "ownerUid" to uid,
                    "teacherUid" to uid,
                    "teacherName" to cleanTeacher,
                    "grade" to grade,
                    "division" to cleanDiv,
                    "classKey" to classKey,
                    "subject" to cleanSubject,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "dueDate" to cleanDue,
                    "memberUids" to memberUids,
                    "allowedEmails" to allowedEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val notifTitle = "नवीन गृहपाठ (${GradeCatalog.classDisplay(grade, cleanDiv)}) • $cleanSubject"
            val notifMessage = "$cleanTitle — $cleanDesc (अंतिम तारीख: $cleanDue) • शिक्षक: $cleanTeacher"
            db.collection("parent_notifications").document(notifId).set(
                mapOf(
                    "ownerUid" to uid,
                    "senderUid" to uid,
                    "senderName" to cleanTeacher,
                    "type" to NotificationType.HOMEWORK.name,
                    "title" to notifTitle.take(150),
                    "message" to notifMessage.take(1000),
                    "grade" to grade,
                    "division" to cleanDiv,
                    "classKey" to classKey,
                    "readByUids" to emptyList<String>(),
                    "memberUids" to memberUids,
                    "allowedEmails" to allowedEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, hwPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHomework(homeworkId: String): Result<Unit> {
        val path = "homeworks/$homeworkId"
        return try {
            requireUserId()
            require(homeworkId.isNotBlank())
            db.collection("homeworks").document(homeworkId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendSchoolNotice(
        grade: Int,
        division: String,
        title: String,
        message: String,
        senderName: String,
        audienceEmails: List<String>
    ): Result<Unit> {
        val notifId = "ntc_${System.currentTimeMillis()}"
        val path = "parent_notifications/$notifId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(150)
            val cleanMsg = message.trim().take(1000)
            require(cleanTitle.length >= 2) { "सूचनेचे शीर्षक प्रविष्ट करा." }
            require(cleanMsg.length >= 2) { "संदेश प्रविष्ट करा." }

            val (memberUids, allowedEmails) = buildAudienceLists(
                extraEmails = audienceEmails,
                maxEmails = 50,
                maxUids = 50
            )
            val classKey = if (grade == 0) "ALL" else GradeCatalog.classKey(grade, division.ifBlank { "अ" })

            db.collection("parent_notifications").document(notifId).set(
                mapOf(
                    "ownerUid" to uid,
                    "senderUid" to uid,
                    "senderName" to senderName.trim().take(100).ifBlank { currentDisplayName() },
                    "type" to NotificationType.SCHOOL_NOTICE.name,
                    "title" to cleanTitle,
                    "message" to cleanMsg,
                    "grade" to grade,
                    "division" to division.take(10),
                    "classKey" to classKey,
                    "readByUids" to emptyList<String>(),
                    "memberUids" to memberUids,
                    "allowedEmails" to allowedEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notification: ParentNotification): Result<Unit> {
        val path = "parent_notifications/${notification.id}"
        return try {
            val uid = requireUserId()
            if (uid in notification.readByUids) return Result.success(Unit)
            val updated = (notification.readByUids + uid).distinct().take(50)
            db.collection("parent_notifications").document(notification.id).update(
                mapOf(
                    "readByUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setupSampleSchoolRecords(): Result<Unit> {
        val path = "teachers/students/timetables"
        return try {
            val uid = requireUserId()
            val email = currentEmailLower()
            val (memberUids, allowedEmails) = buildAudienceLists(maxEmails = 30, maxUids = 30)

            val sampleTeachers = listOf(
                Triple("tch_demo_1", "सौ. सुवर्णा देशमुख", "मराठी") to "TCH101",
                Triple("tch_demo_2", "श्री. अमोल कुलकर्णी", "गणित व विज्ञान") to "TCH102"
            )
            sampleTeachers.forEachIndexed { idx, (triple, code) ->
                val (id, name, subj) = triple
                val tEmail = if (idx == 0 && email.isNotBlank()) email else "teacher${idx + 1}@mazhishala.in"
                val ref = db.collection("teachers").document(id)
                if (!ref.get().await().exists()) {
                    ref.set(
                        mapOf(
                            "ownerUid" to uid,
                            "name" to name,
                            "email" to tEmail,
                            "phone" to "982200110${idx + 1}",
                            "subject" to subj,
                            "teacherCode" to code,
                            "assignedClasses" to listOf("1-अ", "5-अ", "10-अ", "12-अ"),
                            "active" to true,
                            "memberUids" to memberUids,
                            "allowedEmails" to (allowedEmails + tEmail).distinct().take(20),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val sampleStudents = listOf(
                Triple("stu_demo_1", "आरोही जोशी", 1) to Pair(1, "संदीप जोशी"),
                Triple("stu_demo_2", "विराज पाटील", 2) to Pair(5, "राजेश पाटील"),
                Triple("stu_demo_3", "स्वरा शिंदे", 3) to Pair(5, "महेश शिंदे"),
                Triple("stu_demo_4", "प्रणव देशपांडे", 1) to Pair(10, "अनिल देशपांडे"),
                Triple("stu_demo_5", "तन्वी जाधव", 1) to Pair(12, "विजय जाधव")
            )
            sampleStudents.forEachIndexed { idx, (triple, gradeParent) ->
                val (id, name, roll) = triple
                val (grade, pName) = gradeParent
                val ref = db.collection("students").document(id)
                if (!ref.get().await().exists()) {
                    ref.set(
                        mapOf(
                            "ownerUid" to uid,
                            "name" to name,
                            "rollNumber" to roll,
                            "grade" to grade,
                            "division" to "अ",
                            "classKey" to GradeCatalog.classKey(grade, "अ"),
                            "studentCode" to "MS${grade}0$roll",
                            "parentName" to pName,
                            "parentPhone" to "989011220${idx + 1}",
                            "parentEmail" to email.ifBlank { "parent${idx + 1}@mazhishala.in" },
                            "memberUids" to memberUids,
                            "allowedEmails" to allowedEmails,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
