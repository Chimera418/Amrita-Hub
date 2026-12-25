package edu.amrita.allinone.ui.precision

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AutoSyncInterval
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.allinone.ui.theme.AppThemeStyle
import edu.amrita.allinone.ui.theme.PrecisionDottedDivider
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionSwitch
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.allinone.ui.theme.ThemeMode
import edu.amrita.allinone.ui.theme.UiStyle
import edu.amrita.allinone.ui.theme.dotMatrixBackground
import edu.amrita.feedbackautomater.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrecisionSettingsScreen(
    portalState: PortalUiState,
    portalVm: PortalViewModel,
    isFeedbackRunning: Boolean,
    onClearFeedbackPrefs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val context = LocalContext.current
    val studentName = portalState.studentName.trim()
    val studentRoll = portalState.studentRoll.trim()
    val hasStudentInfo = studentName.isNotBlank() || studentRoll.isNotBlank()
    val lastSyncMs = maxOf(portalState.lastAttendanceSyncMs, portalState.lastMarksSyncMs)
    val syncLabel = remember(lastSyncMs) {
        if (lastSyncMs <= 0L) "Not synced yet"
        else "Last synced: " + SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault()).format(Date(lastSyncMs))
    }

    var showAutoSyncDialog by rememberSaveable { mutableStateOf(false) }
    var showAlertsDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirm by rememberSaveable { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = portalVm.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                portalVm.setBackupStatusMessage("Backup saved successfully.")
            } catch (e: Exception) {
                portalVm.setBackupStatusMessage("Export failed: ${e.message ?: "Unable to write file"}")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                portalVm.importBackupJson(raw)
            } catch (e: Exception) {
                portalVm.setBackupStatusMessage("Import failed: ${e.message ?: "Unable to read file"}")
            }
        }
    }

    if (showAutoSyncDialog) {
        AlertDialog(
            onDismissRequest = { showAutoSyncDialog = false },
            title = { Text("Background Auto-Sync") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AutoSyncInterval.entries.forEach { option ->
                        val selected = portalState.autoSyncInterval == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    portalVm.setAutoSyncInterval(option)
                                    showAutoSyncDialog = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option.label, style = PrecisionType.BodyMd)
                            if (selected) Text("ACTIVE", style = PrecisionType.MonoXs, color = p.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAutoSyncDialog = false }) { Text("Close") } }
        )
    }

    if (showAlertsDialog) {
        AlertDialog(
            onDismissRequest = { showAlertsDialog = false },
            title = { Text("Notifications") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { portalVm.setNotifyShortage(!portalState.notifyShortage) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Shortage (<${portalState.minAttendancePercent}%)", style = PrecisionType.BodyMd)
                        PrecisionSwitch(checked = portalState.notifyShortage, onCheckedChange = { portalVm.setNotifyShortage(it) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { portalVm.setNotifyNewMarks(!portalState.notifyNewMarks) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("New Marks Published", style = PrecisionType.BodyMd)
                        PrecisionSwitch(checked = portalState.notifyNewMarks, onCheckedChange = { portalVm.setNotifyNewMarks(it) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { portalVm.setNotifyAttendanceUpdates(!portalState.notifyAttendanceUpdates) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Attendance Updates", style = PrecisionType.BodyMd)
                        PrecisionSwitch(checked = portalState.notifyAttendanceUpdates, onCheckedChange = { portalVm.setNotifyAttendanceUpdates(it) })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAlertsDialog = false }) { Text("Done") } }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign out of MyAmrita?") },
            text = { Text("Clears portal cookies, student profile, and cached attendance & marks from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    portalVm.signOutAndClearPortalCache()
                }) { Text("Sign Out") }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(p.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Dot-Matrix Student Identity Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceContainer)
                    .dotMatrixBackground(p.dotColor)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = (studentName.ifBlank { if (hasStudentInfo) studentRoll else "NOT SIGNED IN" }).uppercase(Locale.ROOT),
                        style = PrecisionType.DotLg,
                        color = p.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (studentRoll.isNotBlank()) {
                        Text(text = studentRoll, style = PrecisionType.MonoSm, color = p.onSurface)
                    }
                    Text(text = syncLabel, style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                }

                Box(
                    modifier = Modifier
                        .clip(PrecisionRadii.Control)
                        .background(p.surfaceContainer)
                        .border(1.dp, p.outlineStrong, PrecisionRadii.Control)
                        .clickable(enabled = !portalState.isSyncing) {
                            if (hasStudentInfo) portalVm.refreshBoth()
                            else portalVm.openInteractiveLogin(SyncTarget.BOTH)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (portalState.isSyncing) "SYNCING..." else if (hasStudentInfo) "SYNC NOW" else "SIGN IN",
                        style = PrecisionType.MonoXs,
                        color = p.onSurface
                    )
                }
            }
        }

        // APPEARANCE SECTION
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APPEARANCE", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PrecisionRadii.Card)
                        .background(p.surfaceContainer)
                        .border(1.dp, p.outline, PrecisionRadii.Card)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // UI Style Switcher (Material 3 vs Precision UI)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Interface Style", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text("Switch between M3 & Precision UI", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        }
                        Row(
                            modifier = Modifier
                                .clip(PrecisionRadii.Control)
                                .background(p.surface)
                                .border(1.dp, p.outline, PrecisionRadii.Control)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            UiStyle.entries.forEach { style ->
                                val selected = portalState.uiStyle == style
                                Box(
                                    modifier = Modifier
                                        .clip(PrecisionRadii.Track)
                                        .background(if (selected) p.secondary else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { portalVm.setUiStyle(style) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (style == UiStyle.MATERIAL_3) "M3" else "PRECISION",
                                        style = PrecisionType.MonoXs,
                                        color = if (selected) p.onSecondary else p.onSurfaceMuted
                                    )
                                }
                            }
                        }
                    }

                    PrecisionDottedDivider()

                    // Accent Color Swatches (All 6 AppThemeStyle palettes!)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Accent Color", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text(portalState.themeStyle.label.uppercase(Locale.ROOT), style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppThemeStyle.entries.forEach { style ->
                                val selected = portalState.themeStyle == style
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(PrecisionRadii.Control)
                                        .background(style.primaryPreview)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) p.onSurface else p.outline,
                                            shape = PrecisionRadii.Control
                                        )
                                        .clickable { portalVm.setThemeStyle(style) }
                                )
                            }
                        }
                    }

                    PrecisionDottedDivider()

                    // Theme Mode Segmented Toggle (DARK | LIGHT | SYS)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Theme", style = PrecisionType.BodyMd, color = p.onSurface)
                        Row(
                            modifier = Modifier
                                .clip(PrecisionRadii.Control)
                                .background(p.surface)
                                .border(1.dp, p.outline, PrecisionRadii.Control)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM).forEach { mode ->
                                val selected = portalState.themeMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(PrecisionRadii.Track)
                                        .background(if (selected) p.secondary else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { portalVm.setThemeMode(mode) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = mode.shortLabel,
                                        style = PrecisionType.MonoXs,
                                        color = if (selected) p.onSecondary else p.onSurfaceMuted
                                    )
                                }
                            }
                        }
                    }

                    PrecisionDottedDivider()

                    // AMOLED Pure Black Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { portalVm.setAmoledBlack(!portalState.amoledBlack) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("AMOLED Pure Black", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text("True #000000 canvas in Dark Mode", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        }
                        PrecisionSwitch(
                            checked = portalState.amoledBlack,
                            onCheckedChange = { portalVm.setAmoledBlack(it) }
                        )
                    }
                }
            }
        }

        // SYNC & PREFERENCES
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SYNC & PREFERENCES", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PrecisionRadii.Card)
                        .background(p.surfaceContainer)
                        .border(1.dp, p.outline, PrecisionRadii.Card)
                ) {
                    // Background Auto-Sync
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAutoSyncDialog = true }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Background Sync", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text(portalState.autoSyncInterval.label, style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        }
                        Text("EDIT", style = PrecisionType.MonoXs, color = p.primary)
                    }

                    if (portalState.autoSyncInterval != AutoSyncInterval.OFF) {
                        PrecisionDottedDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { portalVm.setAutoSyncWifiOnly(!portalState.autoSyncWifiOnly) }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Wi-Fi Only", style = PrecisionType.BodyMd, color = p.onSurface)
                                Text("Skip background sync on mobile data", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                            }
                            PrecisionSwitch(
                                checked = portalState.autoSyncWifiOnly,
                                onCheckedChange = { portalVm.setAutoSyncWifiOnly(it) }
                            )
                        }
                    }

                    PrecisionDottedDivider()

                    // Notifications
                    val anyAlert = portalState.notifyShortage || portalState.notifyNewMarks || portalState.notifyAttendanceUpdates
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAlertsDialog = true }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Notifications", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text(
                                text = if (anyAlert) "Active opt-in alerts configured" else "All off (quiet)",
                                style = PrecisionType.BodySm,
                                color = p.onSurfaceMuted
                            )
                        }
                        Text("CONFIGURE", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                    }

                    PrecisionDottedDivider()

                    // Backup Export / Import
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Local Backup", style = PrecisionType.BodyMd, color = p.onSurface)
                            Text(
                                text = portalState.backupStatusMessage ?: "Credits, grades & mark weights",
                                style = PrecisionType.BodySm,
                                color = p.onSurfaceMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(PrecisionRadii.Control)
                                    .background(p.surface)
                                    .border(1.dp, p.outline, PrecisionRadii.Control)
                                    .clickable { exportBackupLauncher.launch("amrita-hub-backup.json") }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("EXPORT", style = PrecisionType.MonoXs, color = p.onSurface)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(PrecisionRadii.Control)
                                    .background(p.surface)
                                    .border(1.dp, p.outline, PrecisionRadii.Control)
                                    .clickable { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("IMPORT", style = PrecisionType.MonoXs, color = p.onSurface)
                            }
                        }
                    }

                    PrecisionDottedDivider()

                    // Check for Updates
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !portalState.isCheckingUpdate) {
                                val pending = portalState.availableUpdate
                                if (pending != null) {
                                    if (pending.isDirectApk) portalVm.downloadAndInstallUpdate()
                                    else runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pending.downloadUrl)))
                                    }
                                } else {
                                    portalVm.checkForAppUpdate(silent = false)
                                }
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Check for Updates", style = PrecisionType.BodyMd, color = p.onSurface)
                            portalState.updateStatusMessage?.let {
                                Text(it, style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                            }
                        }
                        Text(
                            text = if (portalState.availableUpdate != null)
                                "UPDATE v${portalState.availableUpdate.latestVersion}"
                            else
                                "v${BuildConfig.VERSION_NAME}",
                            style = PrecisionType.MonoXs,
                            color = if (portalState.availableUpdate != null) p.primary else p.onSurfaceMuted
                        )
                    }
                }
            }
        }

        // Account Footer: Destructive Sign Out Button
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Control)
                    .background(p.surfaceContainer)
                    .border(BorderStroke(1.dp, p.error), PrecisionRadii.Control)
                    .clickable(enabled = !portalState.isSyncing && !isFeedbackRunning) {
                        showSignOutConfirm = true
                    }
                    .padding(vertical = 13.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(p.error))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "SIGN OUT & CLEAR CACHED DATA",
                    style = PrecisionType.MonoSm,
                    color = p.onSurface
                )
            }
        }
    }
}
