package edu.amrita.allinone.ui.precision

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AttendanceMetrics
import edu.amrita.allinone.model.AttendanceStatus
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.computeAttendanceMetrics
import edu.amrita.allinone.model.splitCourseCodeAndName
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.allinone.ui.theme.PrecisionDottedDivider
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTag
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.allinone.ui.theme.dotMatrixBackground
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrecisionAttendanceScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val computed = remember(state.attendanceSubjects, state.minAttendancePercent, state.includeMedical) {
        state.attendanceSubjects.map { subject ->
            subject to computeAttendanceMetrics(
                subject = subject,
                minAttendancePercent = state.minAttendancePercent,
                includeMedical = state.includeMedical
            )
        }
    }

    val filtered = remember(computed, state.attendanceStatusFilter, state.attendanceSearch) {
        val q = state.attendanceSearch.trim().lowercase(Locale.ROOT)
        computed.filter { (subj, metrics) ->
            val matchStatus = state.attendanceStatusFilter == null || metrics.status == state.attendanceStatusFilter
            val matchQuery = q.isEmpty() ||
                subj.courseCode.lowercase(Locale.ROOT).contains(q) ||
                subj.courseName.lowercase(Locale.ROOT).contains(q) ||
                subj.faculty.lowercase(Locale.ROOT).contains(q)
            matchStatus && matchQuery
        }
    }

    if (state.attendanceSubjects.isEmpty() && state.attendanceTerms.isEmpty() && !state.isSyncing) {
        PrecisionEmptyPortalState(
            title = "NO ATTENDANCE TELEMETRY",
            subtitle = state.errorMessage ?: "Sign in to MyAmrita once to sync all semesters locally on your device.",
            primaryLabel = "FETCH ATTENDANCE",
            secondaryLabel = "SIGN IN VIA SSO",
            onPrimary = { vm.refreshAttendance() },
            onSecondary = { vm.openInteractiveLogin(SyncTarget.ATTENDANCE) },
            modifier = modifier
        )
        return
    }

    val totalPresent = remember(computed) { computed.sumOf { it.second.effectivePresent } }
    val totalClasses = remember(computed) { computed.sumOf { it.second.effectiveTotal } }
    val overallPct = if (totalClasses > 0) (totalPresent.toDouble() / totalClasses.toDouble()) * 100.0 else 0.0
    val safeCount = remember(computed) { computed.count { it.second.status == AttendanceStatus.SAFE } }
    val warnCount = remember(computed) { computed.count { it.second.status == AttendanceStatus.WARNING } }
    val dangerCount = remember(computed) { computed.count { it.second.status == AttendanceStatus.DANGER } }
    val totalBunkable = remember(computed) { computed.sumOf { it.second.canBunk } }

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = { vm.refreshAttendance() },
        modifier = modifier
            .fillMaxSize()
            .background(p.surface)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.errorMessage != null) {
                item {
                    PrecisionErrorBanner(
                        message = state.errorMessage,
                        onDismiss = { vm.dismissError() }
                    )
                }
            }

            // Dot-Matrix Hero Telemetry Widget
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PrecisionRadii.Card)
                        .background(p.surfaceContainer)
                        .dotMatrixBackground(p.dotColor)
                        .border(1.dp, p.outline, PrecisionRadii.Card)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "OVERALL ATTENDANCE",
                                style = PrecisionType.MonoXs,
                                color = p.onSurfaceMuted
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", overallPct),
                                    style = PrecisionType.DotHero,
                                    color = p.onSurface
                                )
                                Text(
                                    text = "$totalPresent / $totalClasses",
                                    style = PrecisionType.MonoSm,
                                    color = p.onSurfaceMuted,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }

                        val isOverallShortage = overallPct < state.minAttendancePercent && totalClasses > 0
                        PrecisionTag(
                            text = if (isOverallShortage) "LOW $dangerCount" else "SAFE +$totalBunkable",
                            containerColor = if (isOverallShortage) p.primary else p.surface,
                            contentColor = if (isOverallShortage) p.onPrimary else p.onSurface,
                            borderColor = if (isOverallShortage) null else p.outlineStrong,
                            dotColor = if (isOverallShortage) p.onPrimary else p.safe
                        )
                    }

                    PrecisionDottedDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Target % stepper
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "TARGET",
                                style = PrecisionType.MonoXs,
                                color = p.onSurfaceMuted
                            )
                            Row(
                                modifier = Modifier
                                    .clip(PrecisionRadii.Control)
                                    .background(p.surface)
                                    .border(1.dp, p.outline, PrecisionRadii.Control),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clickable { vm.setMinAttendancePercent((state.minAttendancePercent - 1).coerceAtLeast(50)) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("-", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                                }
                                Box(modifier = Modifier.width(1.dp).height(18.dp).background(p.outline))
                                Text(
                                    text = "${state.minAttendancePercent}%",
                                    style = PrecisionType.MonoXs,
                                    color = p.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                                Box(modifier = Modifier.width(1.dp).height(18.dp).background(p.outline))
                                Box(
                                    modifier = Modifier
                                        .clickable { vm.setMinAttendancePercent((state.minAttendancePercent + 1).coerceAtMost(99)) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("+", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                                }
                            }
                        }

                        // ML Toggle pill
                        Row(
                            modifier = Modifier
                                .clip(PrecisionRadii.Control)
                                .background(p.surface)
                                .border(
                                    1.dp,
                                    if (state.includeMedical) p.primary else p.outline,
                                    PrecisionRadii.Control
                                )
                                .clickable { vm.setIncludeMedical(!state.includeMedical) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ML",
                                style = PrecisionType.MonoXs,
                                color = if (state.includeMedical) p.onSurface else p.onSurfaceMuted
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.includeMedical) p.primary else p.outlineStrong)
                            )
                        }
                    }
                }
            }

            // 4-Column Filter Strip
            if (state.attendanceSubjects.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceRecessed)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrecisionFilterTab(
                            label = "ALL (${computed.size})",
                            selected = state.attendanceStatusFilter == null,
                            onClick = { vm.setAttendanceStatusFilter(null) },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "SAFE ($safeCount)",
                            selected = state.attendanceStatusFilter == AttendanceStatus.SAFE,
                            onClick = {
                                vm.setAttendanceStatusFilter(
                                    if (state.attendanceStatusFilter == AttendanceStatus.SAFE) null else AttendanceStatus.SAFE
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "WARN ($warnCount)",
                            selected = state.attendanceStatusFilter == AttendanceStatus.WARNING,
                            onClick = {
                                vm.setAttendanceStatusFilter(
                                    if (state.attendanceStatusFilter == AttendanceStatus.WARNING) null else AttendanceStatus.WARNING
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "LOW ($dangerCount)",
                            selected = state.attendanceStatusFilter == AttendanceStatus.DANGER,
                            onClick = {
                                vm.setAttendanceStatusFilter(
                                    if (state.attendanceStatusFilter == AttendanceStatus.DANGER) null else AttendanceStatus.DANGER
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Course Ledger Module
            if (filtered.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Card)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Card)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.attendanceSubjects.isEmpty())
                                "NO RECORDS FOR THIS TERM YET"
                            else
                                "NO COURSES MATCH CURRENT FILTER",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceMuted
                        )
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Card)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Card)
                    ) {
                        filtered.forEachIndexed { idx, (subject, metrics) ->
                            if (idx > 0) {
                                PrecisionDottedDivider()
                            }
                            PrecisionAttendanceRow(
                                subject = subject,
                                metrics = metrics,
                                minAttendancePercent = state.minAttendancePercent,
                                includeMedical = state.includeMedical
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionAttendanceRow(
    subject: AttendanceSubject,
    metrics: AttendanceMetrics,
    minAttendancePercent: Int,
    includeMedical: Boolean
) {
    val p = PrecisionTheme.colors
    var expanded by rememberSaveable(subject.courseCode, subject.serialNumber) { mutableStateOf(false) }
    var extraAttend by rememberSaveable(subject.courseCode, subject.serialNumber) { mutableIntStateOf(0) }
    var extraBunk by rememberSaveable(subject.courseCode, subject.serialNumber) { mutableIntStateOf(0) }

    val (cleanCode, cleanName) = remember(subject.courseCode, subject.courseName) {
        splitCourseCodeAndName(subject.courseCode, subject.courseName)
    }

    val statusDotColor = when (metrics.status) {
        AttendanceStatus.SAFE -> p.safe
        AttendanceStatus.WARNING -> p.warning
        AttendanceStatus.DANGER -> p.primary
    }

    val barFillColor = when (metrics.status) {
        AttendanceStatus.SAFE -> p.secondary
        AttendanceStatus.WARNING -> p.warning
        AttendanceStatus.DANGER -> p.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        if (cleanCode.isNotBlank()) {
                            Text(
                                text = cleanCode.uppercase(Locale.ROOT),
                                style = PrecisionType.MonoXs,
                                color = p.onSurfaceMuted
                            )
                        }
                        when {
                            metrics.status == AttendanceStatus.DANGER -> PrecisionTag(
                                text = "ATTEND ${metrics.needToAttend}",
                                containerColor = p.primary,
                                contentColor = p.onPrimary,
                                borderColor = null
                            )
                            metrics.canBunk == 0 -> PrecisionTag(
                                text = "SAFE 0",
                                containerColor = p.surface,
                                contentColor = p.warning,
                                borderColor = p.warning
                            )
                            else -> PrecisionTag(
                                text = "BUNK ${metrics.canBunk}",
                                containerColor = p.surface,
                                contentColor = p.onSurface,
                                borderColor = p.outlineStrong
                            )
                        }
                    }
                    Text(
                        text = cleanName.ifBlank { subject.courseCode },
                        style = PrecisionType.HeadlineMd,
                        color = p.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.US, "%.1f%%", metrics.percentage),
                        style = PrecisionType.DotLg,
                        color = if (metrics.status == AttendanceStatus.WARNING) p.warning else p.onSurface
                    )
                    Text(
                        text = "${metrics.effectivePresent} / ${metrics.effectiveTotal}",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                }
            }

            // Thin 4dp progress bar with vertical target tick mark
            val fraction = (metrics.percentage / 100.0).toFloat().coerceIn(0f, 1f)
            val tickFraction = (minAttendancePercent / 100.0).toFloat().coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(PrecisionRadii.Track)
                        .background(p.surfaceRecessed)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(PrecisionRadii.Track)
                            .background(barFillColor)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(tickFraction)
                        .height(8.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .width(1.5.dp)
                            .height(8.dp)
                            .background(
                                if (metrics.status == AttendanceStatus.SAFE) p.primary else p.onSurface
                            )
                    )
                }
            }
        }

        // Expandable Recessed What-If Simulator
        AnimatedVisibility(visible = expanded) {
            val projected = remember(subject, minAttendancePercent, includeMedical, extraAttend, extraBunk) {
                computeAttendanceMetrics(
                    subject = subject,
                    minAttendancePercent = minAttendancePercent,
                    includeMedical = includeMedical,
                    extraAttend = extraAttend,
                    extraBunk = extraBunk
                )
            }
            val projColor = when (projected.status) {
                AttendanceStatus.SAFE -> p.safe
                AttendanceStatus.WARNING -> p.warning
                AttendanceStatus.DANGER -> p.primary
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.surfaceRecessed)
            ) {
                PrecisionDottedDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WHAT-IF SIMULATOR",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceMuted
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Projected: %.1f%% · %s",
                                projected.percentage,
                                projected.status.label
                            ),
                            style = PrecisionType.MonoXs,
                            color = projColor
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PrecisionSimButton(
                            label = "-1",
                            textColor = p.onSurface,
                            onClick = {
                                if (extraBunk > 0) extraBunk--
                                else if (extraAttend > 0) extraAttend--
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionSimButton(
                            label = "+1 Attend",
                            textColor = p.safe,
                            onClick = { extraAttend++ },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionSimButton(
                            label = "+1 Bunk",
                            textColor = p.warning,
                            onClick = { extraBunk++ },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionSimButton(
                            label = "Reset",
                            textColor = p.onSurfaceMuted,
                            onClick = {
                                extraAttend = 0
                                extraBunk = 0
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (extraAttend > 0 || extraBunk > 0) {
                        Text(
                            text = "+$extraAttend attend · +$extraBunk bunk → ${projected.message}",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceMuted
                        )
                    } else if (subject.faculty.isNotBlank()) {
                        Text(
                            text = "FACULTY: ${subject.faculty}",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionSimButton(
    label: String,
    textColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    Box(
        modifier = modifier
            .clip(PrecisionRadii.Control)
            .background(if (p.isDark) p.surface else p.surfaceContainer)
            .border(1.dp, p.outline, PrecisionRadii.Control)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = PrecisionType.MonoXs,
            color = textColor,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PrecisionFilterTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    Box(
        modifier = modifier
            .clip(PrecisionRadii.Track)
            .background(if (selected) p.secondary else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = PrecisionType.MonoXs,
            color = if (selected) p.onSecondary else p.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PrecisionErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    val p = PrecisionTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PrecisionRadii.Control)
            .background(p.primaryTint)
            .border(1.dp, p.error, PrecisionRadii.Control)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = message,
            style = PrecisionType.MonoXs,
            color = p.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = "DISMISS",
            style = PrecisionType.MonoXs,
            color = p.error,
            modifier = Modifier.clickable(onClick = onDismiss)
        )
    }
}

@Composable
internal fun PrecisionEmptyPortalState(
    title: String,
    subtitle: String,
    primaryLabel: String,
    secondaryLabel: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.surface)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PrecisionRadii.Card)
                .background(p.surfaceContainer)
                .dotMatrixBackground(p.dotColor)
                .border(1.dp, p.outline, PrecisionRadii.Card)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(p.primary)
                )
                Text(text = title, style = PrecisionType.DotTitle, color = p.onSurface)
            }
            Text(text = subtitle, style = PrecisionType.BodySm, color = p.onSurfaceMuted)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Control)
                    .background(p.primary)
                    .clickable(onClick = onPrimary)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = primaryLabel, style = PrecisionType.MonoSm, color = p.onPrimary)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Control)
                    .background(p.surface)
                    .border(BorderStroke(1.dp, p.outlineStrong), PrecisionRadii.Control)
                    .clickable(onClick = onSecondary)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = secondaryLabel, style = PrecisionType.MonoXs, color = p.onSurface)
            }
        }
    }
}
