package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.SchoolRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.model.UiState
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HomeworkAndNotificationsScreen
import com.example.ui.screens.TimetableScreen
import com.example.ui.theme.MazhiShalaTheme
import com.example.viewmodel.SchoolViewModel
import com.example.viewmodel.UiEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_ATTENDANCE = "attendance"
const val ROUTE_TIMETABLE = "timetable"
const val ROUTE_HOMEWORK = "homework"
const val ROUTE_ADMIN = "admin"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val appDestinations = listOf(
    NavDestination(ROUTE_DASHBOARD, R.string.nav_dashboard, Icons.Rounded.Dashboard, "nav_dashboard"),
    NavDestination(ROUTE_ATTENDANCE, R.string.nav_attendance, Icons.Rounded.Checklist, "nav_attendance"),
    NavDestination(ROUTE_TIMETABLE, R.string.nav_timetable, Icons.Rounded.CalendarMonth, "nav_timetable"),
    NavDestination(ROUTE_HOMEWORK, R.string.nav_homework, Icons.AutoMirrored.Rounded.Assignment, "nav_homework"),
    NavDestination(ROUTE_ADMIN, R.string.nav_admin, Icons.Rounded.AdminPanelSettings, "nav_admin")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SchoolNotificationHelper.ensureChannel(this)
        setContent {
            MazhiShalaTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            MainSchoolApp(currentUserId = user.uid)
        }
    }
}

@Composable
fun MainSchoolApp(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SchoolViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SchoolViewModel(SchoolRepository(db), currentUserId)
            }
        }
    )

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val status = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (status != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.LocalPushNotification -> {
                    SchoolNotificationHelper.showNotification(
                        context = context,
                        notificationId = event.id,
                        title = event.title,
                        body = event.body
                    )
                    snackbarHostState.showSnackbar("नवीन सूचना: ${event.title}")
                }
            }
        }
    }

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val linkedTeacher by viewModel.linkedTeacher.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val adminUnlocked by viewModel.adminUnlocked.collectAsStateWithLifecycle()
    val selectedGrade by viewModel.selectedGrade.collectAsStateWithLifecycle()
    val selectedDivision by viewModel.selectedDivision.collectAsStateWithLifecycle()
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val teachersState by viewModel.teachersState.collectAsStateWithLifecycle()
    val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
    val timetableState by viewModel.timetableState.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val homeworksState by viewModel.homeworksState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()

    val unreadCount = ((notificationsState as? UiState.Success)?.data ?: emptyList())
        .count { currentUserId !in it.readByUids }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_DASHBOARD

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        appDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(id = dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    if (dest.route == ROUTE_HOMEWORK && unreadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(unreadCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        ) {
                                            Icon(dest.icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        appDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(id = dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    if (dest.route == ROUTE_HOMEWORK && unreadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(unreadCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        ) {
                                            Icon(dest.icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            DashboardScreen(
                                userProfile = userProfile,
                                linkedTeacher = linkedTeacher,
                                activeRole = activeRole,
                                selectedGrade = selectedGrade,
                                selectedDivision = selectedDivision,
                                selectedDateKey = selectedDateKey,
                                studentsState = studentsState,
                                teachersState = teachersState,
                                timetableState = timetableState,
                                attendanceState = attendanceState,
                                homeworksState = homeworksState,
                                notificationsState = notificationsState,
                                currentUserId = currentUserId,
                                onRoleSelected = viewModel::switchRole,
                                onGradeSelected = viewModel::selectGrade,
                                onDivisionSelected = viewModel::selectDivision,
                                onNavigateToAttendance = { navigateTo(ROUTE_ATTENDANCE) },
                                onNavigateToTimetable = { navigateTo(ROUTE_TIMETABLE) },
                                onNavigateToHomework = { navigateTo(ROUTE_HOMEWORK) },
                                onNavigateToAdmin = { navigateTo(ROUTE_ADMIN) },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                        composable(ROUTE_ATTENDANCE) {
                            AttendanceScreen(
                                selectedGrade = selectedGrade,
                                selectedDivision = selectedDivision,
                                selectedDateKey = selectedDateKey,
                                isBusy = isBusy,
                                studentsState = studentsState,
                                attendanceState = attendanceState,
                                onGradeSelected = viewModel::selectGrade,
                                onDivisionSelected = viewModel::selectDivision,
                                onDateSelected = viewModel::selectDateKey,
                                onMarkAttendance = viewModel::markAttendance,
                                onSendOneClickAbsentAlert = viewModel::sendOneClickAbsentAlert,
                                onSendBulkAbsentAlerts = viewModel::sendBulkAbsentAlerts,
                                onNavigateToAdmin = { navigateTo(ROUTE_ADMIN) }
                            )
                        }
                        composable(ROUTE_TIMETABLE) {
                            TimetableScreen(
                                activeRole = activeRole,
                                currentUserId = currentUserId,
                                selectedGrade = selectedGrade,
                                selectedDivision = selectedDivision,
                                isBusy = isBusy,
                                timetableState = timetableState,
                                onGradeSelected = viewModel::selectGrade,
                                onDivisionSelected = viewModel::selectDivision,
                                onSaveSlot = viewModel::saveTimetableSlot,
                                onDeleteSlot = viewModel::deleteTimetableSlot
                            )
                        }
                        composable(ROUTE_HOMEWORK) {
                            HomeworkAndNotificationsScreen(
                                activeRole = activeRole,
                                currentUserId = currentUserId,
                                selectedGrade = selectedGrade,
                                selectedDivision = selectedDivision,
                                isBusy = isBusy,
                                homeworksState = homeworksState,
                                notificationsState = notificationsState,
                                onGradeSelected = viewModel::selectGrade,
                                onDivisionSelected = viewModel::selectDivision,
                                onCreateHomework = viewModel::createHomework,
                                onDeleteHomework = viewModel::deleteHomework,
                                onMarkNotificationRead = viewModel::markNotificationRead
                            )
                        }
                        composable(ROUTE_ADMIN) {
                            AdminPanelScreen(
                                adminUnlocked = adminUnlocked,
                                isBusy = isBusy,
                                teachersState = teachersState,
                                studentsState = studentsState,
                                onUnlockAdmin = { password, onError ->
                                    viewModel.unlockAdmin(password, onSuccess = {}, onError = onError)
                                },
                                onLockAdmin = viewModel::lockAdmin,
                                onChangeAdminPassword = { cur, next, onResult ->
                                    viewModel.changeAdminPassword(
                                        currentPassword = cur,
                                        newPassword = next,
                                        onSuccess = { onResult(null) },
                                        onError = { err -> onResult(err) }
                                    )
                                },
                                onSaveTeacher = viewModel::saveTeacher,
                                onToggleTeacherActive = viewModel::toggleTeacherActive,
                                onDeleteTeacher = viewModel::deleteTeacher,
                                onSaveStudent = viewModel::saveStudent,
                                onDeleteStudent = viewModel::deleteStudent,
                                onSendSchoolNotice = viewModel::sendSchoolNotice,
                                onSetupSampleRecords = viewModel::setupSampleRecords
                            )
                        }
                    }
                }
            }
        }
    }
}
