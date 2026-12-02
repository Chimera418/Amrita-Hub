package edu.amrita.allinone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.allinone.ui.components.PortalLoginDialog
import edu.amrita.allinone.ui.screens.AllInOneSettingsScreen
import edu.amrita.allinone.ui.screens.AttendanceScreen
import edu.amrita.allinone.ui.screens.FeedbackHostScreen
import edu.amrita.allinone.ui.screens.GpaCalculatorScreen
import edu.amrita.allinone.ui.screens.MarksScreen
import edu.amrita.allinone.ui.theme.AmritaHubTheme
import edu.amrita.allinone.ui.theme.AppThemeStyle
import edu.amrita.allinone.ui.theme.MikuBrand
import edu.amrita.feedbackautomater.R
import edu.amrita.feedbackautomater.ui.MainViewModel
import kotlinx.coroutines.launch

class AllInOneActivity : ComponentActivity() {

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            AllInOneAppShell()
        }
    }
}

private enum class MainDestination(val title: String, val navLabel: String) {
    ATTENDANCE("Attendance", "Attendance"),
    MARKS("Marks", "Marks"),
    FEEDBACK("Feedback Automater", "Feedback Automater"),
    GPA("GPA Calculator", "GPA Calculator")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllInOneAppShell(
    portalVm: PortalViewModel = viewModel(),
    feedbackVm: MainViewModel = viewModel()
) {
    val portalState by portalVm.uiState.collectAsState()
    val feedbackState by feedbackVm.uiState.collectAsState()

    val selectedIndex = portalState.selectedTabIndex.coerceIn(0, MainDestination.entries.lastIndex)
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirm by rememberSaveable { mutableStateOf(false) }
    var dismissUpdateStrip by rememberSaveable { mutableStateOf(false) }
    var feedbackSubTab by rememberSaveable { mutableIntStateOf(0) }
    val destination = MainDestination.entries[selectedIndex]
    val context = LocalContext.current

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && showSettings) {
        showSettings = false
    }

    if (portalState.showLoginDialog) {
        PortalLoginDialog(
            onDismiss = { portalVm.closeInteractiveLogin() },
            onSignedIn = { portalVm.onInteractiveLoginSuccess() }
        )
    }

    val showProgress = portalState.isSyncing || feedbackState.isRunning
    val queuedCount = feedbackState.queueItems.size + feedbackState.batchItems.size

    val isMiku = portalState.themeStyle == AppThemeStyle.MIKU_TEAL
    val studentName = portalState.studentName.trim()
    val studentRoll = portalState.studentRoll.trim()
    val hasStudentInfo = studentName.isNotBlank() || studentRoll.isNotBlank()
    val isSignedIn = hasStudentInfo ||
        portalState.attendanceSubjects.isNotEmpty() ||
        portalState.rawMarkRows.isNotEmpty() ||
        portalState.lastAttendanceSyncMs > 0L ||
        portalState.lastMarksSyncMs > 0L
    val studentLabel = listOf(studentName, studentRoll)
        .filter { it.isNotBlank() }
        .joinToString(" • ")

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign out of MyAmrita?") },
            text = {
                Text("This clears your portal session, student profile, and cached attendance & marks from this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        portalVm.signOutAndClearPortalCache()
                    }
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    AmritaHubTheme(style = portalState.themeStyle, amoledBlack = portalState.amoledBlack) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showSettings,
        drawerContent = {
            ModalDrawerSheet {
                // Branded Drawer Header (Heavy Miku x Amrita Magenta banner when Miku theme is active)
                if (isMiku) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MikuBrand.MagentaDeep,
                                        Color(0xFF1B192E),
                                        MikuBrand.TealDeep
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_amrita_logo),
                                contentDescription = "Amrita Hub Logo",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, MikuBrand.Teal, RoundedCornerShape(14.dp))
                            )
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Amrita Hub",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MikuBrand.Teal.copy(alpha = 0.22f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, MikuBrand.Teal)
                                    ) {
                                        Text(
                                            text = "01",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MikuBrand.TealGlow,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Amrita Bengaluru • Attendance • Marks • GPA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MikuBrand.TealGlow.copy(alpha = 0.92f)
                                )
                                if (hasStudentInfo) {
                                    Spacer(Modifier.height(6.dp))
                                    if (studentName.isNotBlank()) {
                                        Text(
                                            text = studentName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (studentRoll.isNotBlank()) {
                                        Text(
                                            text = studentRoll,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(MikuBrand.MagentaBright, MikuBrand.Teal)
                                )
                            )
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_amrita_logo),
                            contentDescription = "Amrita Hub Logo",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Amrita Hub",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Amrita Bengaluru • Attendance • Marks • GPA",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasStudentInfo) {
                                Spacer(Modifier.height(4.dp))
                                if (studentName.isNotBlank()) {
                                    Text(
                                        text = studentName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (studentRoll.isNotBlank()) {
                                    Text(
                                        text = studentRoll,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))
                }

                NavigationDrawerItem(
                    label = { Text(MainDestination.ATTENDANCE.navLabel) },
                    selected = !showSettings && destination == MainDestination.ATTENDANCE,
                    onClick = {
                        showSettings = false
                        portalVm.setSelectedTab(MainDestination.ATTENDANCE.ordinal)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Rounded.EventAvailable, contentDescription = null) },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text(MainDestination.MARKS.navLabel) },
                    selected = !showSettings && destination == MainDestination.MARKS,
                    onClick = {
                        showSettings = false
                        portalVm.setSelectedTab(MainDestination.MARKS.ordinal)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Rounded.Grade, contentDescription = null) },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text(MainDestination.GPA.navLabel) },
                    selected = !showSettings && destination == MainDestination.GPA,
                    onClick = {
                        showSettings = false
                        portalVm.setSelectedTab(MainDestination.GPA.ordinal)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Rounded.Calculate, contentDescription = null) },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text(MainDestination.FEEDBACK.navLabel) },
                    selected = !showSettings && destination == MainDestination.FEEDBACK,
                    onClick = {
                        showSettings = false
                        portalVm.setSelectedTab(MainDestination.FEEDBACK.ordinal)
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Rounded.AutoMode, contentDescription = null) },
                    badge = if (feedbackState.isRunning) {
                        { Badge { Text("Live") } }
                    } else null,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                NavigationDrawerItem(
                    label = { Text("Settings & About") },
                    selected = showSettings,
                    onClick = {
                        showSettings = true
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    badge = if (portalState.availableUpdate != null) {
                        { Badge { Text("New") } }
                    } else null,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text(if (isSignedIn) "Sign Out" else "Sign In to MyAmrita") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        if (!portalState.isSyncing) {
                            if (isSignedIn) {
                                showSignOutConfirm = true
                            } else {
                                portalVm.openInteractiveLogin(SyncTarget.BOTH)
                            }
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (isSignedIn) Icons.AutoMirrored.Rounded.Logout else Icons.AutoMirrored.Rounded.Login,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!showSettings) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_amrita_logo),
                                        contentDescription = "Amrita Hub Logo",
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column {
                                    Text(if (showSettings) "Settings & About" else destination.title)
                                    if (portalState.isSyncing && portalState.syncStatus.isNotBlank()) {
                                        Text(
                                            text = portalState.syncStatus,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (studentLabel.isNotBlank() && !showSettings) {
                                        Text(
                                            text = studentLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        },
                        navigationIcon = {
                            if (showSettings) {
                                IconButton(onClick = { showSettings = false }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                }
                            } else {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                                }
                            }
                        },
                        actions = {
                            if (!showSettings && (destination == MainDestination.ATTENDANCE || destination == MainDestination.MARKS)) {
                                IconButton(
                                    onClick = {
                                        if (destination == MainDestination.ATTENDANCE) {
                                            portalVm.refreshAttendance()
                                        } else {
                                            portalVm.refreshMarks()
                                        }
                                    },
                                    enabled = !portalState.isSyncing
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh from MyAmrita")
                                }
                            }
                            if (!showSettings) {
                                IconButton(
                                    onClick = {
                                        if (isSignedIn) {
                                            showSignOutConfirm = true
                                        } else {
                                            portalVm.openInteractiveLogin(SyncTarget.BOTH)
                                        }
                                    },
                                    enabled = !portalState.isSyncing
                                ) {
                                    Icon(
                                        imageVector = if (isSignedIn) Icons.AutoMirrored.Rounded.Logout else Icons.AutoMirrored.Rounded.Login,
                                        contentDescription = if (isSignedIn) "Sign out of MyAmrita" else "Sign in to MyAmrita"
                                    )
                                }
                            }
                        }
                    )
                    if (showProgress) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (isMiku) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.5.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(MikuBrand.Teal, MikuBrand.MagentaBright, MikuBrand.Teal)
                                    )
                                )
                        )
                    }

                    val pendingUpdate = portalState.availableUpdate
                    if (!showSettings && pendingUpdate != null && !dismissUpdateStrip) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            portalState.isDownloadingUpdate -> {
                                                val pct = portalState.updateDownloadProgress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
                                                "Downloading v${pendingUpdate.latestVersion}…$pct"
                                            }
                                            !portalState.downloadedUpdatePath.isNullOrBlank() ->
                                                "v${pendingUpdate.latestVersion} ready to install"
                                            else -> "Update v${pendingUpdate.latestVersion} available"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            if (pendingUpdate.isDirectApk) {
                                                portalVm.downloadAndInstallUpdate()
                                            } else {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pendingUpdate.downloadUrl)))
                                                }
                                            }
                                        },
                                        enabled = !portalState.isDownloadingUpdate
                                    ) {
                                        Text(
                                            text = when {
                                                portalState.isDownloadingUpdate -> "Downloading"
                                                !portalState.downloadedUpdatePath.isNullOrBlank() -> "Install"
                                                else -> "Download"
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (!portalState.isDownloadingUpdate) {
                                        IconButton(
                                            onClick = { dismissUpdateStrip = true },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Dismiss update notice",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                if (portalState.isDownloadingUpdate) {
                                    val prog = portalState.updateDownloadProgress
                                    if (prog != null) {
                                        LinearProgressIndicator(
                                            progress = { prog },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                // Contextual bottom bar: shown only where sub-navigation is needed (Feedback Automater)
                if (!showSettings && destination == MainDestination.FEEDBACK) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = feedbackSubTab == 0,
                            onClick = { feedbackSubTab = 0 },
                            icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                            label = { Text("Single") }
                        )
                        NavigationBarItem(
                            selected = feedbackSubTab == 1,
                            onClick = { feedbackSubTab = 1 },
                            icon = {
                                BadgedBox(badge = {
                                    if (queuedCount > 0) Badge { Text(queuedCount.toString()) }
                                }) {
                                    Icon(Icons.Rounded.Queue, contentDescription = null)
                                }
                            },
                            label = { Text("Queue") }
                        )
                        NavigationBarItem(
                            selected = feedbackSubTab == 2,
                            onClick = { feedbackSubTab = 2 },
                            icon = {
                                BadgedBox(badge = {
                                    if (feedbackState.isRunning) Badge()
                                }) {
                                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null)
                                }
                            },
                            label = { Text("Logs") }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    showSettings -> AllInOneSettingsScreen(
                        portalState = portalState,
                        portalVm = portalVm,
                        isFeedbackRunning = feedbackState.isRunning,
                        onClearFeedbackPrefs = { feedbackVm.clearSavedPreferences() }
                    )
                    destination == MainDestination.ATTENDANCE -> AttendanceScreen(portalState, portalVm)
                    destination == MainDestination.MARKS -> MarksScreen(portalState, portalVm)
                    destination == MainDestination.GPA -> GpaCalculatorScreen(portalState, portalVm)
                    else -> FeedbackHostScreen(
                        vm = feedbackVm,
                        subTab = feedbackSubTab,
                        onSubTabChange = { feedbackSubTab = it }
                    )
                }
            }
        }
    }
    }
}
