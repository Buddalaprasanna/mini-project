package com.smartattendance.ai.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.smartattendance.ai.AppContainer
import com.smartattendance.ai.auth.ActiveUser
import com.smartattendance.ai.ui.components.AdminPinDialog
import com.smartattendance.ai.ui.screens.AttendanceHistoryScreen
import com.smartattendance.ai.ui.screens.HomeDashboardScreen
import com.smartattendance.ai.ui.screens.LiveAttendanceScreen
import com.smartattendance.ai.ui.screens.LoginScreen
import com.smartattendance.ai.ui.screens.ManageStudentsScreen
import com.smartattendance.ai.ui.screens.RegisterStudentScreen
import com.smartattendance.ai.ui.screens.ReportsScreen
import com.smartattendance.ai.ui.screens.SettingsScreen
import com.smartattendance.ai.ui.screens.TeachersScreen
import com.smartattendance.ai.ui.screens.UserProfileScreen
import com.smartattendance.ai.viewmodel.HistoryReportsViewModel
import com.smartattendance.ai.viewmodel.HomeViewModel
import com.smartattendance.ai.viewmodel.LiveAttendanceViewModel
import com.smartattendance.ai.viewmodel.LoginViewModel
import com.smartattendance.ai.viewmodel.ManageStudentsViewModel
import com.smartattendance.ai.viewmodel.ProfileViewModel
import com.smartattendance.ai.viewmodel.RegisterStudentViewModel
import com.smartattendance.ai.viewmodel.SettingsViewModel
import com.smartattendance.ai.viewmodel.TeachersViewModel

enum class AppDestination(
    val route: String,
    val title: String,
    val icon: ImageVector,
    val requiresAdminPin: Boolean = false
) {
    Home("home", "Home", Icons.Default.Home),
    Register("register", "Register", Icons.Default.PersonAdd),
    Manage("manage", "Manage Students", Icons.Default.ManageAccounts, requiresAdminPin = true),
    Teachers("teachers", "Teachers & Guide", Icons.Default.School),
    LiveAttendance("live", "Live", Icons.Default.CameraAlt),
    History("history", "History", Icons.Default.History),
    Reports("reports", "Reports", Icons.Default.Assessment),
    Profile("profile", "My Profile", Icons.Default.AccountCircle),
    Settings("settings", "Settings", Icons.Default.Settings, requiresAdminPin = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAttendanceNavHost(container: AppContainer) {
    val context = LocalContext.current
    val activeUser by container.authSessionManager.activeUser.collectAsStateWithLifecycle()
    val settings by container.settingsStore.settings.collectAsStateWithLifecycle()

    val loginVm: LoginViewModel = viewModel(factory = LoginViewModel.factory(container))
    val profileVm: ProfileViewModel = viewModel(factory = ProfileViewModel.factory(container))
    val homeVm: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val registerVm: RegisterStudentViewModel = viewModel(factory = RegisterStudentViewModel.factory(context, container))
    val manageVm: ManageStudentsViewModel = viewModel(factory = ManageStudentsViewModel.factory(context, container))
    val teachersVm: TeachersViewModel = viewModel(factory = TeachersViewModel.factory(context, container))
    val liveVm: LiveAttendanceViewModel = viewModel(factory = LiveAttendanceViewModel.factory(container))
    val historyReportsVm: HistoryReportsViewModel = viewModel(factory = HistoryReportsViewModel.factory(context, container))
    val settingsVm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(context, container))

    var initialSetupRoute by remember { mutableStateOf(AppDestination.Teachers) }

    when (val user = activeUser) {
        ActiveUser.LoggedOut -> {
            Scaffold(
                topBar = {
                    TopAppBar(title = { Text("Smart Attendance AI — Login") })
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    LoginScreen(
                        viewModel = loginVm,
                        onOpenFirstTimeSetup = { initialSetupRoute = AppDestination.Teachers },
                        onOpenStudentSelfRegister = { initialSetupRoute = AppDestination.Register }
                    )
                }
            }
        }

        is ActiveUser.StudentUser -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("${user.student.name} (${user.student.usn})") },
                        actions = {
                            IconButton(onClick = { container.authSessionManager.logout() }) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout")
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    UserProfileScreen(viewModel = profileVm)
                }
            }
        }

        is ActiveUser.FirstTimeSetup -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                if (initialSetupRoute == AppDestination.Teachers) {
                                    "Setup Teacher Profile"
                                } else {
                                    "Student Self-Registration"
                                }
                            )
                        },
                        actions = {
                            IconButton(onClick = { container.authSessionManager.logout() }) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Back to Login")
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    if (initialSetupRoute == AppDestination.Teachers) {
                        TeachersScreen(viewModel = teachersVm)
                    } else {
                        RegisterStudentScreen(viewModel = registerVm)
                    }
                }
            }
        }

        is ActiveUser.TeacherUser -> {
            val navController = rememberNavController()
            var pendingProtectedDestination by remember { mutableStateOf<AppDestination?>(null) }
            var adminUnlockedThisSession by remember { mutableStateOf(false) }

            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: AppDestination.Home.route

            val navigateTo: (AppDestination) -> Unit = { target ->
                if (target.requiresAdminPin && settings.adminPinEnabled && !adminUnlockedThisSession) {
                    pendingProtectedDestination = target
                } else {
                    navController.navigate(target.route) {
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }

            pendingProtectedDestination?.let { target ->
                AdminPinDialog(
                    onVerify = { pin -> container.settingsStore.verifyAdminPin(pin) },
                    onSuccess = {
                        adminUnlockedThisSession = true
                        pendingProtectedDestination = null
                        navController.navigate(target.route) {
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onDismiss = { pendingProtectedDestination = null }
                )
            }

            val bottomTabs = listOf(
                AppDestination.Home,
                AppDestination.Register,
                AppDestination.LiveAttendance,
                AppDestination.History,
                AppDestination.Profile
            )

            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            val activeTitle = AppDestination.entries.firstOrNull { it.route == currentRoute }?.title
                                ?: "Smart Attendance AI"
                            Text(activeTitle)
                        },
                        actions = {
                            IconButton(onClick = { navigateTo(AppDestination.Teachers) }) {
                                Icon(Icons.Default.School, contentDescription = "Teachers & Guide")
                            }
                            IconButton(onClick = { navigateTo(AppDestination.Manage) }) {
                                Icon(Icons.Default.ManageAccounts, contentDescription = "Manage Students")
                            }
                            IconButton(onClick = { navigateTo(AppDestination.Reports) }) {
                                Icon(Icons.Default.Assessment, contentDescription = "Reports")
                            }
                            IconButton(onClick = { navigateTo(AppDestination.Settings) }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                            IconButton(onClick = { container.authSessionManager.logout() }) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout")
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        bottomTabs.forEach { dest ->
                            val selected = when (dest) {
                                AppDestination.Register -> currentRoute == AppDestination.Register.route ||
                                    currentRoute == AppDestination.Manage.route ||
                                    currentRoute == AppDestination.Teachers.route
                                AppDestination.History -> currentRoute == AppDestination.History.route ||
                                    currentRoute == AppDestination.Reports.route
                                else -> currentRoute == dest.route
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.title) },
                                label = { Text(dest.title) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = AppDestination.Home.route,
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(AppDestination.Home.route) {
                        HomeDashboardScreen(viewModel = homeVm, onNavigate = navigateTo)
                    }
                    composable(AppDestination.Register.route) {
                        RegisterStudentScreen(viewModel = registerVm)
                    }
                    composable(AppDestination.Manage.route) {
                        ManageStudentsScreen(viewModel = manageVm)
                    }
                    composable(AppDestination.Teachers.route) {
                        TeachersScreen(viewModel = teachersVm)
                    }
                    composable(AppDestination.LiveAttendance.route) {
                        LiveAttendanceScreen(viewModel = liveVm)
                    }
                    composable(AppDestination.History.route) {
                        AttendanceHistoryScreen(
                            viewModel = historyReportsVm,
                            onOpenReports = { navigateTo(AppDestination.Reports) }
                        )
                    }
                    composable(AppDestination.Reports.route) {
                        ReportsScreen(viewModel = historyReportsVm)
                    }
                    composable(AppDestination.Profile.route) {
                        UserProfileScreen(
                            viewModel = profileVm,
                            onOpenLiveAttendance = { navigateTo(AppDestination.LiveAttendance) }
                        )
                    }
                    composable(AppDestination.Settings.route) {
                        SettingsScreen(viewModel = settingsVm)
                    }
                }
            }
        }
    }
}
