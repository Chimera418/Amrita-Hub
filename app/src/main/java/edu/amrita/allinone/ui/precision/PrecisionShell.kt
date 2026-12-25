package edu.amrita.allinone.ui.precision

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.theme.PrecisionIconButton
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.allinone.ui.theme.glassSurface
import edu.amrita.feedbackautomater.ui.MainUiState
import edu.amrita.feedbackautomater.ui.MainViewModel
import java.util.Locale

private fun compactTermLabel(term: AcademicTermOption?): String {
    if (term == null) return "Term"
    val raw = term.label.trim()
    val semMatch = Regex("(?:Sem(?:ester)?\\s*0?(\\d+))", RegexOption.IGNORE_CASE).find(raw)
    if (semMatch != null) {
        val num = semMatch.groupValues[1].toIntOrNull()
        if (num != null) return String.format(Locale.US, "Sem %d", num)
    }
    return raw.take(12)
}

/**
 * Glass UI Shell (Tactile Soft-Glass — iOS 18 / Arc restraint):
 * - Clean translucent top bar with natural title, student subtitle, soft pill term selector & circular glass buttons
 * - Sleek floating pill bottom navigation bar hovering above the system nav bar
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
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !p.isDark
                controller.isAppearanceLightNavigationBars = !p.isDark
            }
        }
    }
    val showProgress = portalState.isSyncing || feedbackState.isRunning

    val title = when {
        showSettings -> "Settings"
        selectedTabIndex == 0 -> "Attendance"
        selectedTabIndex == 1 -> "Marks"
        selectedTabIndex == 2 -> "GPA Calculator"
        else -> "Feedback"
    }

    val studentSubtitle = remember(portalState.studentName, portalState.studentRoll) {
        listOf(portalState.studentName.trim(), portalState.studentRoll.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Glass Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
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
                                            .background(p.surfaceContainer)
                                            .border(1.dp, p.outline, PrecisionRadii.Control)
                                            .clickable(enabled = !portalState.isSyncing) { termMenuOpen = true }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${compactTermLabel(selectedTerm)} ▾",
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
                        if (!showSettings && studentSubtitle.isNotEmpty()) {
                            Text(
                                text = studentSubtitle,
                                style = PrecisionType.BodySm,
                                color = p.onSurfaceMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    tint = if (showSearch) p.primary else p.onSurfaceMuted,
                                    modifier = Modifier.size(18.dp)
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
                            showDot = portalState.isSyncing
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Sync",
                                tint = p.onSurfaceMuted,
                                modifier = Modifier.size(18.dp)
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
                                tint = if (showSettings) p.primary else p.onSurfaceMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Inline Soft-Glass Search Field
                if (showSearch && !showSettings && (selectedTabIndex == 0 || selectedTabIndex == 1)) {
                    val query = if (selectedTabIndex == 0) portalState.attendanceSearch else portalState.marksSearch
                    val placeholder = if (selectedTabIndex == 0) "Search course, code, or faculty…" else "Search course or code…"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outlineStrong, PrecisionRadii.Control)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(placeholder, style = PrecisionType.BodySm, color = p.onSurfaceTertiary)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { next ->
                                    if (selectedTabIndex == 0) portalVm.setAttendanceSearch(next)
                                    else portalVm.setMarksSearch(next)
                                },
                                singleLine = true,
                                textStyle = PrecisionType.BodyMd.copy(color = p.onSurface),
                                cursorBrush = SolidColor(p.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty()) {
                            Text(
                                text = "Clear",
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

                // Optional Update Banner
                val pendingUpdate = portalState.availableUpdate
                if (!showSettings && pendingUpdate != null && !dismissUpdateStrip) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(PrecisionRadii.Control)
                            .background(p.primaryTint)
                            .border(1.dp, p.primary.copy(alpha = 0.35f), PrecisionRadii.Control)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (portalState.isDownloadingUpdate)
                                "Downloading v${pendingUpdate.latestVersion}…"
                            else
                                "Update v${pendingUpdate.latestVersion} available",
                            style = PrecisionType.BodySm,
                            color = p.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Install",
                                style = PrecisionType.MonoSm,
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
                                style = PrecisionType.MonoMd,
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }

            // Active Screen Content (extra bottom padding reserved for floating pill bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    showSettings -> PrecisionSettingsScreen(
                        portalState = portalState,
                        portalVm = portalVm,
                        isFeedbackRunning = feedbackState.isRunning,
                        onClearFeedbackPrefs = { feedbackVm.clearSavedPreferences() },
                        modifier = Modifier.padding(bottom = 84.dp)
                    )
                    selectedTabIndex == 0 -> PrecisionAttendanceScreen(
                        state = portalState,
                        vm = portalVm,
                        modifier = Modifier.padding(bottom = 84.dp)
                    )
                    selectedTabIndex == 1 -> PrecisionMarksScreen(
                        state = portalState,
                        vm = portalVm,
                        modifier = Modifier.padding(bottom = 84.dp)
                    )
                    selectedTabIndex == 2 -> PrecisionGpaScreen(
                        state = portalState,
                        vm = portalVm,
                        modifier = Modifier.padding(bottom = 84.dp)
                    )
                    else -> PrecisionFeedbackScreen(
                        vm = feedbackVm,
                        subTab = feedbackSubTab,
                        onSubTabChange = onFeedbackSubTabChange,
                        modifier = Modifier.padding(bottom = 84.dp)
                    )
                }
            }
        }

        // Sleek Floating Pill Bottom Bar
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (p.isDark) 16.dp else 10.dp,
                        shape = PrecisionRadii.Control,
                        clip = false
                    )
                    .glassSurface(
                        colors = p,
                        shape = PrecisionRadii.Control,
                        backgroundColor = p.floatingBarBg,
                        borderColor = p.outlineStrong
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GlassBottomNavPill(
                    label = "Attendance",
                    icon = Icons.Rounded.EventAvailable,
                    selected = !showSettings && selectedTabIndex == 0,
                    onClick = {
                        onToggleSettings(false)
                        onSelectTab(0)
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassBottomNavPill(
                    label = "Marks",
                    icon = Icons.Rounded.Grade,
                    selected = !showSettings && selectedTabIndex == 1,
                    onClick = {
                        onToggleSettings(false)
                        onSelectTab(1)
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassBottomNavPill(
                    label = "GPA",
                    icon = Icons.Rounded.Calculate,
                    selected = !showSettings && selectedTabIndex == 2,
                    onClick = {
                        onToggleSettings(false)
                        onSelectTab(2)
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassBottomNavPill(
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
}

@Composable
private fun GlassBottomNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLiveDot: Boolean = false
) {
    val p = PrecisionTheme.colors
    val pillBg = if (selected) p.primaryTint else androidx.compose.ui.graphics.Color.Transparent
    val contentColor = if (selected) p.primary else p.onSurfaceMuted

    Column(
        modifier = modifier
            .height(48.dp)
            .clip(PrecisionRadii.Control)
            .background(pillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            if (showLiveDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(p.primary)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = PrecisionType.LabelXs,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
