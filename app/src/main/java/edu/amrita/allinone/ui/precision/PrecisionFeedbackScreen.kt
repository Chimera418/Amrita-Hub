package edu.amrita.allinone.ui.precision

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.ui.theme.PrecisionDottedDivider
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.feedbackautomater.model.FeedbackMode
import edu.amrita.feedbackautomater.model.LogLevel
import edu.amrita.feedbackautomater.model.RatingScheme
import edu.amrita.feedbackautomater.ui.ActiveRunType
import edu.amrita.feedbackautomater.ui.MainUiState
import edu.amrita.feedbackautomater.ui.MainViewModel
import edu.amrita.feedbackautomater.ui.screens.ActivityLogScreen
import edu.amrita.feedbackautomater.ui.screens.MultiStudentScreen

private fun precisionModeLabel(mode: FeedbackMode) = when (mode) {
    FeedbackMode.TLP -> "TLP"
    FeedbackMode.COURSE -> "Course"
    FeedbackMode.BOTH -> "Course + TLP"
    FeedbackMode.VIDYA -> "AmritaVidya"
}

@Composable
fun PrecisionFeedbackScreen(
    vm: MainViewModel,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val state by vm.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    val queuedCount = state.queueItems.size + state.batchItems.size

    state.completionSummary?.let { summary ->
        LaunchedEffect(summary) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        AlertDialog(
            onDismissRequest = { vm.dismissCompletionSummary() },
            title = { Text(summary.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(summary.subtitle)
                    Text("Done: ${summary.doneCount}")
                    Text("Already done: ${summary.skippedCount}")
                    Text("Failed: ${summary.failedCount}")
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.dismissCompletionSummary() }) { Text("Close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.dismissCompletionSummary()
                    onSubTabChange(2)
                }) { Text("View logs") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(p.surface)
    ) {
        // Top 3-Way Segmented Glass Pill: Single | Queue (N) | Logs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(PrecisionRadii.Control)
                .background(p.surfaceContainer)
                .border(1.dp, p.outline, PrecisionRadii.Control)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PrecisionFilterTab(
                label = "Single",
                selected = subTab == 0,
                onClick = { onSubTabChange(0) },
                modifier = Modifier.weight(1f)
            )
            PrecisionFilterTab(
                label = if (queuedCount > 0) "Queue ($queuedCount)" else "Queue",
                selected = subTab == 1,
                onClick = { onSubTabChange(1) },
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(PrecisionRadii.Track)
                    .background(if (subTab == 2) p.primaryTint else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSubTabChange(2) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (state.isRunning) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(p.primary)
                        )
                    }
                    Text(
                        text = "Logs",
                        style = PrecisionType.MonoXs,
                        color = if (subTab == 2) p.primary else p.onSurfaceMuted
                    )
                }
            }
        }

        when (subTab) {
            0 -> PrecisionFeedbackSinglePane(state = state, vm = vm)
            1 -> MultiStudentScreen(state = state, vm = vm, modifier = Modifier.weight(1f))
            else -> PrecisionFeedbackLogsPane(state = state, vm = vm, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PrecisionFeedbackSinglePane(
    state: MainUiState,
    vm: MainViewModel
) {
    val p = PrecisionTheme.colors
    val isVidya = state.mode == FeedbackMode.VIDYA
    val running = state.isRunning
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var ratingDropdownOpen by remember { mutableStateOf(false) }
    val canStart = state.emailOrUsername.isNotBlank() && (isVidya || state.password.isNotBlank())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Single Run Configuration Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceContainer)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Roll Number / Email Input
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isVidya) "ROLL NUMBER" else "ROLL NUMBER OR AMRITA EMAIL",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Control)
                            .background(p.surface)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (state.emailOrUsername.isEmpty()) {
                            Text(
                                text = "BL.EN.U4CSE21042",
                                style = PrecisionType.MonoSm,
                                color = p.onSurfaceTertiary
                            )
                        }
                        BasicTextField(
                            value = state.emailOrUsername,
                            onValueChange = { if (!running) vm.updateSingleCredentials(email = it) },
                            enabled = !running,
                            singleLine = true,
                            textStyle = PrecisionType.MonoSm.copy(color = p.onSurface),
                            cursorBrush = SolidColor(p.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Password Input
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isVidya) "PASSWORD (BLANK = DEFAULT)" else "PASSWORD (IN-MEMORY ONLY)",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceMuted
                        )
                        Text(
                            text = if (showPassword) "HIDE" else "SHOW",
                            style = PrecisionType.MonoXs,
                            color = p.primary,
                            modifier = Modifier.clickable { showPassword = !showPassword }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Control)
                            .background(p.surface)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (state.password.isEmpty()) {
                            Text(
                                text = "••••••••",
                                style = PrecisionType.MonoSm,
                                color = p.onSurfaceTertiary
                            )
                        }
                        BasicTextField(
                            value = state.password,
                            onValueChange = { if (!running) vm.updateSingleCredentials(password = it) },
                            enabled = !running,
                            singleLine = true,
                            textStyle = PrecisionType.MonoSm.copy(color = p.onSurface),
                            cursorBrush = SolidColor(p.primary),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2x2 Portal Target Selector
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("PORTAL TARGET", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                    val modes = FeedbackMode.entries
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (rowIdx in 0 until modes.size step 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (colIdx in 0..1) {
                                    val m = modes.getOrNull(rowIdx + colIdx) ?: continue
                                    val selected = state.mode == m
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(PrecisionRadii.Control)
                                            .background(if (selected) p.secondary else p.surface)
                                            .border(
                                                1.dp,
                                                if (selected) p.secondary else p.outline,
                                                PrecisionRadii.Control
                                            )
                                            .clickable(enabled = !running) { vm.setMode(m) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = precisionModeLabel(m),
                                            style = PrecisionType.MonoXs,
                                            color = if (selected) p.onSecondary else p.onSurfaceMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Rating Preset Selector (3 quick presets + dropdown for all options)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("RATING PRESET", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                        Box {
                            Text(
                                text = "ALL OPTIONS ▾",
                                style = PrecisionType.MonoXs,
                                color = p.onSurfaceMuted,
                                modifier = Modifier.clickable(enabled = !running) { ratingDropdownOpen = true }
                            )
                            DropdownMenu(
                                expanded = ratingDropdownOpen,
                                onDismissRequest = { ratingDropdownOpen = false }
                            ) {
                                val opts = if (isVidya) RatingScheme.batchOptions else RatingScheme.singleOptions
                                opts.forEach { scheme ->
                                    DropdownMenuItem(
                                        text = { Text(scheme.label) },
                                        onClick = {
                                            vm.updateSingleCredentials(rating = scheme)
                                            ratingDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val quickOptions = listOf(
                            RatingScheme.EXCELLENT to "5 · MAX",
                            RatingScheme.VERY_GOOD to "4 · HIGH",
                            RatingScheme.RANDOM_MOSTLY_EXCELLENT to "RAND 4–5"
                        )
                        quickOptions.forEach { (scheme, shortLabel) ->
                            val selected = state.selectedRating == scheme
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(PrecisionRadii.Control)
                                    .background(if (selected) p.surfaceElevated else p.surface)
                                    .border(
                                        1.dp,
                                        if (selected) p.outlineStrong else p.outline,
                                        PrecisionRadii.Control
                                    )
                                    .clickable(enabled = !running) { vm.updateSingleCredentials(rating = scheme) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = PrecisionType.MonoXs,
                                    color = if (selected) p.onSurface else p.onSurfaceMuted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Primary Accent CTA
                val isSingleActive = state.activeRunType == ActiveRunType.SINGLE
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PrecisionRadii.Control)
                        .background(
                            when {
                                isSingleActive -> p.error
                                canStart && !running -> p.primary
                                else -> p.surfaceElevated
                            }
                        )
                        .clickable(enabled = isSingleActive || (canStart && !running)) {
                            if (isSingleActive) vm.cancelActiveRun() else vm.startSingleRun()
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSingleActive) "STOP AUTOMATION" else "RUN AUTOMATION",
                        style = PrecisionType.MonoSm,
                        color = when {
                            isSingleActive -> androidx.compose.ui.graphics.Color.White
                            canStart && !running -> p.onPrimary
                            else -> p.onSurfaceTertiary
                        }
                    )
                }
            }
        }

        // Terminal-Style Live Execution Panel
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceRecessed)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (running) p.primary else p.outlineStrong)
                        )
                        Text("ON-DEVICE RUNNER", style = PrecisionType.MonoXs, color = p.onSurface)
                    }
                    Text("LOCAL · HTTPS", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                }

                PrecisionDottedDivider()

                val recentLogs = remember(state.logs) { state.logs.takeLast(6) }
                if (recentLogs.isEmpty()) {
                    Text(
                        text = "[READY] Waiting for run. Credentials stay strictly in-memory on this device.",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        recentLogs.forEach { log ->
                            val lineColor = when (log.level) {
                                LogLevel.SUCCESS -> p.safe
                                LogLevel.ERROR -> p.error
                                LogLevel.WARN -> p.warning
                                else -> p.onSurfaceMuted
                            }
                            Text(
                                text = "[${log.timestamp}] ${log.message}",
                                style = PrecisionType.MonoXs,
                                color = lineColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionFeedbackLogsPane(
    state: MainUiState,
    vm: MainViewModel,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    if (state.logs.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "NO EXECUTION LOGS YET",
                style = PrecisionType.MonoXs,
                color = p.onSurfaceMuted
            )
        }
    } else {
        ActivityLogScreen(state = state, vm = vm, modifier = modifier)
    }
}
