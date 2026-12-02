package edu.amrita.allinone.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.engine.AppUpdateInfo
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.allinone.ui.theme.AppThemeStyle
import edu.amrita.feedbackautomater.BuildConfig
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllInOneSettingsScreen(
    portalState: PortalUiState,
    portalVm: PortalViewModel,
    isFeedbackRunning: Boolean,
    onClearFeedbackPrefs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val studentName = portalState.studentName.trim()
    val studentRoll = portalState.studentRoll.trim()
    val hasStudentInfo = studentName.isNotBlank() || studentRoll.isNotBlank()
    val rowColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirm by rememberSaveable { mutableStateOf(false) }

    if (showThemeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Choose Theme",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                AppThemeStyle.entries.forEach { style ->
                    val selected = portalState.themeStyle == style
                    val subtitle = if (style == AppThemeStyle.DYNAMIC_YOU && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        "Requires Android 12+"
                    } else {
                        style.subtitle
                    }
                    ListItem(
                        headlineContent = {
                            Text(
                                text = style.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        supportingContent = { Text(subtitle) },
                        leadingContent = {
                            ThemeSwatchPair(
                                primary = style.primaryPreview,
                                accent = style.accentPreview
                            )
                        },
                        trailingContent = {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                Color.Transparent
                            }
                        ),
                        modifier = Modifier.clickable {
                            portalVm.setThemeStyle(style)
                            showThemeSheet = false
                        }
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Open Source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "100% On-Device",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Amrita Hub talks directly to students.amrita.edu and Microsoft SSO from your phone. Passwords, sessions, and OTPs are never saved or sent to any third-party server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Open-Source Libraries",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Built with Kotlin, Jetpack Compose, Material 3, AndroidX WebKit, OkHttp, and Jsoup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign out & clear cache?") },
            text = {
                Text("This removes your MyAmrita session, student profile, and cached attendance & marks from this device.")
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp)
    ) {
        // GitHub Release Update Banner (only shown when a newer release exists)
        portalState.availableUpdate?.let { update ->
            UpdateAvailableBannerCard(
                update = update,
                isDownloading = portalState.isDownloadingUpdate,
                progress = portalState.updateDownloadProgress,
                downloadedBytes = portalState.updateDownloadedBytes,
                totalBytes = portalState.updateTotalBytes,
                isDownloaded = !portalState.downloadedUpdatePath.isNullOrBlank(),
                needsInstallPermission = portalState.updateNeedsInstallPermission,
                errorMessage = portalState.updateDownloadError,
                onDirectDownload = {
                    if (update.isDirectApk) {
                        portalVm.downloadAndInstallUpdate()
                    } else {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)))
                        }
                    }
                },
                onOpenReleasePage = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                    }
                }
            )
        }

        // ---- ACCOUNT ----
        SettingsSectionHeader("Account")

        ListItem(
            leadingContent = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            },
            headlineContent = {
                Text(
                    text = when {
                        studentName.isNotBlank() -> studentName
                        studentRoll.isNotBlank() -> studentRoll
                        else -> "Not signed in"
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Text(
                    text = when {
                        studentName.isNotBlank() && studentRoll.isNotBlank() -> studentRoll
                        hasStudentInfo -> "Synced with MyAmrita"
                        else -> "Sign in to fetch attendance, marks & profile"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = rowColors
        )

        ListItem(
            leadingContent = { Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null) },
            headlineContent = { Text(if (hasStudentInfo) "Switch Account" else "Sign In to MyAmrita") },
            supportingContent = { Text("Microsoft SSO + MFA on your device") },
            colors = rowColors,
            modifier = Modifier.clickable(enabled = !portalState.isSyncing) {
                portalVm.openInteractiveLogin(SyncTarget.BOTH)
            }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.Sync, contentDescription = null) },
            headlineContent = { Text("Sync Attendance & Marks") },
            supportingContent = {
                Text(if (portalState.isSyncing) portalState.syncStatus.ifBlank { "Syncing…" } else "Fetch latest records for all terms")
            },
            colors = rowColors,
            modifier = Modifier.clickable(enabled = !portalState.isSyncing) {
                portalVm.refreshBoth()
            }
        )

        ListItem(
            leadingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            headlineContent = {
                Text("Sign Out & Clear Cache", color = MaterialTheme.colorScheme.error)
            },
            supportingContent = { Text("Removes cookies and cached portal data") },
            colors = rowColors,
            modifier = Modifier.clickable(enabled = !portalState.isSyncing) {
                showSignOutConfirm = true
            }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // ---- APPEARANCE ----
        SettingsSectionHeader("Appearance")

        ListItem(
            leadingContent = { Icon(Icons.Rounded.Palette, contentDescription = null) },
            headlineContent = { Text("Theme") },
            supportingContent = { Text(portalState.themeStyle.label) },
            trailingContent = {
                ThemeSwatchPair(
                    primary = portalState.themeStyle.primaryPreview,
                    accent = portalState.themeStyle.accentPreview
                )
            },
            colors = rowColors,
            modifier = Modifier.clickable { showThemeSheet = true }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.DarkMode, contentDescription = null) },
            headlineContent = { Text("AMOLED Pure Black") },
            supportingContent = { Text("True #000000 surfaces in Dark Mode") },
            trailingContent = {
                Switch(
                    checked = portalState.amoledBlack,
                    onCheckedChange = { portalVm.setAmoledBlack(it) }
                )
            },
            colors = rowColors,
            modifier = Modifier.clickable { portalVm.setAmoledBlack(!portalState.amoledBlack) }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // ---- FEEDBACK & BACKGROUND ----
        SettingsSectionHeader("Feedback & Background")

        ListItem(
            leadingContent = { Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null) },
            headlineContent = { Text("Unrestricted Battery Use") },
            supportingContent = { Text("Prevents Android from stopping background feedback runs") },
            colors = rowColors,
            modifier = Modifier.clickable {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
            headlineContent = { Text("Forget Saved Feedback Details") },
            supportingContent = { Text("Clears remembered roll number and rating preference") },
            colors = rowColors,
            modifier = Modifier.clickable(enabled = !isFeedbackRunning) {
                onClearFeedbackPrefs()
            }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // ---- UPDATES & ABOUT ----
        SettingsSectionHeader("About")

        ListItem(
            leadingContent = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
            headlineContent = { Text("Check for Updates") },
            supportingContent = {
                Text(
                    text = portalState.updateStatusMessage ?: "Version ${BuildConfig.VERSION_NAME}",
                    color = if (portalState.availableUpdate != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingContent = {
                if (portalState.isCheckingUpdate) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            },
            colors = rowColors,
            modifier = Modifier.clickable(enabled = !portalState.isCheckingUpdate) {
                portalVm.checkForAppUpdate(silent = false)
            }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.Code, contentDescription = null) },
            headlineContent = { Text("GitHub — Chimera418") },
            supportingContent = { Text("github.com/Chimera418/Amrita-Hub") },
            trailingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            colors = rowColors,
            modifier = Modifier.clickable {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Chimera418/Amrita-Hub"))
                    )
                }
            }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.Language, contentDescription = null) },
            headlineContent = { Text("Website") },
            supportingContent = { Text("chimera-realm.foo") },
            trailingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            colors = rowColors,
            modifier = Modifier.clickable {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://chimera-realm.foo"))
                    )
                }
            }
        )

        ListItem(
            leadingContent = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null) },
            headlineContent = { Text("Privacy & Open Source") },
            supportingContent = { Text("On-device processing & libraries") },
            colors = rowColors,
            modifier = Modifier.clickable { showPrivacyDialog = true }
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Amrita Hub v${BuildConfig.VERSION_NAME} • Amrita Bengaluru",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun ThemeSwatchPair(primary: Color, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(primary)
        )
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

@Composable
private fun UpdateAvailableBannerCard(
    update: AppUpdateInfo,
    isDownloading: Boolean,
    progress: Float?,
    downloadedBytes: Long,
    totalBytes: Long,
    isDownloaded: Boolean,
    needsInstallPermission: Boolean,
    errorMessage: String?,
    onDirectDownload: () -> Unit,
    onOpenReleasePage: () -> Unit
) {
    val sizeLabel = if (update.assetSizeBytes > 0L) {
        String.format(Locale.US, " (%.1f MB)", update.assetSizeBytes / (1024.0 * 1024.0))
    } else ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NewReleases,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update v${update.latestVersion} available",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Installed: v${BuildConfig.VERSION_NAME}$sizeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            if (update.releaseNotes.isNotBlank()) {
                Text(
                    text = update.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        val pct = (progress * 100).toInt()
                        val dlMb = downloadedBytes / (1024.0 * 1024.0)
                        val totMb = totalBytes / (1024.0 * 1024.0)
                        Text(
                            text = String.format(Locale.US, "Downloading… %d%% (%.1f / %.1f MB)", pct, dlMb, totMb),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Downloading…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (needsInstallPermission) {
                Text(
                    text = "Allow \"Install unknown apps\" for Amrita Hub, then tap Install Update again.",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDirectDownload,
                    enabled = !isDownloading,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            isDownloading -> "Downloading…"
                            isDownloaded -> "Install Update"
                            update.isDirectApk -> "Download & Install"
                            else -> "Get Update"
                        }
                    )
                }
                OutlinedButton(
                    onClick = onOpenReleasePage,
                    enabled = !isDownloading
                ) {
                    Text("Browser")
                }
            }
        }
    }
}
