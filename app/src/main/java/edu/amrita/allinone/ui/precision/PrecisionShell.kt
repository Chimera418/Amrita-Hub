package edu.amrita.allinone.ui.precision

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.theme.PrecisionHairline
import edu.amrita.allinone.ui.theme.PrecisionIconButton
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.feedbackautomater.ui.MainUiState
import edu.amrita.feedbackautomater.ui.MainViewModel
import java.util.Locale

private fun compactTermLabel(term: AcademicTermOption?): String {
    if (term == null) return "TERM"
    val raw = term.label.trim()
    val semMatch = Regex("(?:Sem(?:ester)?\\s*0?(\\d+))", RegexOption.IGNORE_CASE).find(raw)
    if (semMatch != null) {
        val num = semMatch.groupValues[1].toIntOrNull()
        if (num != null) return String.format(Locale.US, "SEM %02d", num)
    }
    return raw.take(10).uppercase(Locale.ROOT)
}

/**
 * Full non-Material 3 Precision / Nothing OS shell:
 * - Sticky 48dp top bar with wordmark/title, [SEM ▾] picker, and 32dp bordered icon buttons
 * - Flat docked 56dp 4-tab bottom bar with 1px top hairline and active accent dot
 */
@Composable
fun PrecisionAppShell(
    selectedTabIndex: Int,
    showSettings: Boolean,
    showSearch: Boolean,
    dismissUpdateStrip: Boolean,
    feedbackSubTab: Int,
    portalState: PortalUiState,
    feedbackState: MainUiState,
    portalVm: PortalViewModel,
    feedbackVm: MainViewModel,
    onSelectTab: (Int) -> Unit,
    onToggleSettings: (Boolean) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onDismissUpdateStrip: () -> Unit,
    onFeedbackSubTabChange: (Int) -> Unit
) {
    val p = PrecisionTheme.colors
    val context = LocalContext.current
    val showProgress = portalState.isSyncing || feedbackState.isRunning

    val title = when {
        showSettings -> "SETTINGS"
        selectedTabIndex == 0 -> "AMRITA HUB"
        selectedTabIndex == 1 -> "MARKS"
        selectedTabIndex == 2 -> "GPA CALCULATOR"
        else -> "FEEDBACK"
    }

    val activeTerms: List<AcademicTermOption> = when (selectedTabIndex) {
        1 -> portalState.marksTerms
        else -> portalState.attendanceTerms
    }
    val activeTermId = when (selectedTabIndex) {
        1 -> portalState.selectedMarksTermId
        2 -> portalState.selectedGpaTermId.ifBlank { portalState.selectedAttendanceTermId }
        else -> portalState.selectedAttendanceTermId
    }
    val selectedTerm = activeTerms.firstOrNull { it.id == activeTermId }
        ?: activeTerms.firstOrNull { it.selected }
        ?: activeTerms.firstOrNull()

    var termMenuOpen by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = p.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = PrecisionType.DotTitle,
                            color = p.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!showSettings && activeTerms.isNotEmpty() && selectedTabIndex in 0..2) {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .clip(PrecisionRadii.Control)
                                        .border(1.dp, p.outline, PrecisionRadii.Control)
                                        .clickable(enabled = !portalState.isSyncing) { termMenuOpen = true }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "[${compactTermLabel(selectedTerm)} ▾]",
                                        style = PrecisionType.MonoXs,
                                        color = p.onSurfaceMuted,
                                        maxLines = 1
                                    )
                                }
                                DropdownMenu(
                                    expanded = termMenuOpen,
                                    onDismissRequest = { termMenuOpen = false }
                                ) {
                                    activeTerms.forEach { term ->
                                        DropdownMenuItem(
                                            text = { Text(term.label) },
                                            onClick = {
                                                termMenuOpen = false
                                                when (selectedTabIndex) {
                                                    0 -> portalVm.selectAttendanceTerm(term.id)
                                                    1 -> portalVm.selectMarksTerm(term.id)
                                                    2 -> portalVm.selectGpaTerm(term.id)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!showSettings && (selectedTabIndex == 0 || selectedTabIndex == 1)) {
                            PrecisionIconButton(
                                onClick = {
                                    if (showSearch) {
                                        onToggleSearch(false)
                                        portalVm.setAttendanceSearch("")
                                        portalVm.setMarksSearch("")
                                    } else {
                                        onToggleSearch(true)
                                    }
                                },
                                active = showSearch
                            ) {
                                Icon(
                                    imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = if (showSearch) p.onSecondary else p.onSurfaceMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        PrecisionIconButton(
                            onClick = {
                                when {
                                    selectedTabIndex == 1 -> portalVm.refreshMarks()
                                    selectedTabIndex == 0 -> portalVm.refreshAttendance()
                                    else -> portalVm.refreshBoth()
                                }
                            },
                            enabled = !portalState.isSyncing,
                            showDot = portalState.isSyncing || portalState.availableUpdate != null
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Sync",
                                tint = p.onSurfaceMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        PrecisionIconButton(
                            onClick = { onToggleSettings(!showSettings) },
                            active = showSettings,
                            showDot = !showSettings && portalState.availableUpdate != null
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = if (showSettings) p.onSecondary else p.onSurfaceMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Inline Precision Search Field
                if (showSearch && !showSettings && (selectedTabIndex == 0 || selectedTabIndex == 1)) {
                    val query = if (selectedTabIndex == 0) portalState.attendanceSearch else portalState.marksSearch
                    val placeholder = if (selectedTabIndex == 0) "SEARCH COURSE, CODE, FACULTY..." else "SEARCH COURSE OR CODE..."
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceRecessed)
                            .border(1.dp, p.outlineStrong, PrecisionRadii.Control)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(placeholder, style = PrecisionType.MonoXs, color = p.onSurfaceTertiary)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { next ->
                                    if (selectedTabIndex == 0) portalVm.setAttendanceSearch(next)
                                    else portalVm.setMarksSearch(next)
                                },
                                singleLine = true,
                                textStyle = PrecisionType.MonoSm.copy(color = p.onSurface),
                                cursorBrush = SolidColor(p.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty()) {
                            Text(
                                text = "CLR",
                                style = PrecisionType.MonoXs,
                                color = p.primary,
                                modifier = Modifier.clickable {
                                    if (selectedTabIndex == 0) portalVm.setAttendanceSearch("")
                                    else portalVm.setMarksSearch("")
                                }
                            )
                        }
                    }
                }

                // Optional Update Strip
                val pendingUpdate = portalState.availableUpdate
                if (!showSettings && pendingUpdate != null && !dismissUpdateStrip) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.primaryTint)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (portalState.isDownloadingUpdate)
                                "DOWNLOADING v${pendingUpdate.latestVersion}..."
                            else
                                "UPDATE v${pendingUpdate.latestVersion} AVAILABLE",
                            style = PrecisionType.MonoXs,
                            color = p.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "INSTALL",
                                style = PrecisionType.MonoXs,
                                color = p.primary,
                                modifier = Modifier.clickable(enabled = !portalState.isDownloadingUpdate) {
                                    if (pendingUpdate.isDirectApk) portalVm.downloadAndInstallUpdate()
                                    else runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pendingUpdate.downloadUrl)))
                                    }
                                }
                            )
                            Text(
                                text = "×",
                                style = PrecisionType.MonoSm,
                                color = p.onSurfaceMuted,
                                modifier = Modifier.clickable(onClick = onDismissUpdateStrip)
                            )
                        }
                    }
                }

                if (showProgress) {
                    LinearProgressIndicator(
                        color = p.primary,
                        trackColor = p.outline,
                        modifier = Modifier.fillMaxWidth().height(2.dp)
                    )
                } else {
                    PrecisionHairline()
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (p.isDark) p.surface else p.surfaceContainer)
                    .navigationBarsPadding()
            ) {
                PrecisionHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrecisionBottomNavItem(
                        label = "Attendance",
                        icon = Icons.Rounded.EventAvailable,
                        selected = !showSettings && selectedTabIndex == 0,
                        onClick = {
                            onToggleSettings(false)
                            onSelectTab(0)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrecisionBottomNavItem(
                        label = "Marks",
                        icon = Icons.Rounded.Grade,
                        selected = !showSettings && selectedTabIndex == 1,
                        onClick = {
                            onToggleSettings(false)
                            onSelectTab(1)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrecisionBottomNavItem(
                        label = "GPA",
                        icon = Icons.Rounded.Calculate,
                        selected = !showSettings && selectedTabIndex == 2,
                        onClick = {
                            onToggleSettings(false)
                            onSelectTab(2)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PrecisionBottomNavItem(
                        label = "Feedback",
                        icon = Icons.Rounded.AutoMode,
                        selected = !showSettings && selectedTabIndex == 3,
                        showLiveDot = feedbackState.isRunning,
                        onClick = {
                            onToggleSettings(false)
                            onSelectTab(3)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(p.surface)
                .padding(innerPadding)
        ) {
            when {
                showSettings -> PrecisionSettingsScreen(
                    portalState = portalState,
                    portalVm = portalVm,
                    isFeedbackRunning = feedbackState.isRunning,
                    onClearFeedbackPrefs = { feedbackVm.clearSavedPreferences() }
                )
                selectedTabIndex == 0 -> PrecisionAttendanceScreen(portalState, portalVm)
                selectedTabIndex == 1 -> PrecisionMarksScreen(portalState, portalVm)
                selectedTabIndex == 2 -> PrecisionGpaScreen(portalState, portalVm)
                else -> PrecisionFeedbackScreen(
                    vm = feedbackVm,
                    subTab = feedbackSubTab,
                    onSubTabChange = onFeedbackSubTabChange
                )
            }
        }
    }
}

@Composable
private fun PrecisionBottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLiveDot: Boolean = false
) {
    val p = PrecisionTheme.colors
    Column(
        modifier = modifier
            .height(56.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) p.onSurface else p.onSurfaceMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (selected || showLiveDot) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(p.primary)
                )
            }
            Text(
                text = label,
                style = PrecisionType.LabelXs,
                color = if (selected) p.onSurface else p.onSurfaceMuted,
                maxLines = 1
            )
        }
    }
}
