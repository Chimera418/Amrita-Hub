package edu.amrita.allinone.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.MenuAnchorType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import edu.amrita.allinone.ui.theme.LocalIsMikuTheme
import edu.amrita.allinone.ui.theme.MikuBrand
import edu.amrita.feedbackautomater.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AttendanceCourseDiff
import edu.amrita.allinone.model.AttendanceMetrics
import edu.amrita.allinone.model.AttendanceStatus
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.computeAttendanceMetrics
import edu.amrita.allinone.model.gpaCourseKey
import edu.amrita.allinone.model.splitCourseCodeAndName
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.feedbackautomater.ui.theme.Semantic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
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
        AttendanceEmptyState(
            errorMessage = state.errorMessage,
            onFetch = { vm.refreshAttendance() },
            onSignIn = { vm.openInteractiveLogin(SyncTarget.ATTENDANCE) },
            modifier = modifier
        )
        return
    }

    val summary = remember(computed) {
        val present = computed.sumOf { it.second.effectivePresent }
        val classes = computed.sumOf { it.second.effectiveTotal }
        val pct = if (classes > 0) (present.toDouble() / classes.toDouble()) * 100.0 else 0.0
        val safe = computed.count { it.second.status == AttendanceStatus.SAFE }
        val warn = computed.count { it.second.status == AttendanceStatus.WARNING }
        val danger = computed.count { it.second.status == AttendanceStatus.DANGER }
        val bunkable = computed.sumOf { it.second.canBunk }
        AttendanceSummaryStats(present, classes, pct, safe, warn, danger, bunkable)
    }
    val totalPresent = summary.totalPresent
    val totalClasses = summary.totalClasses
    val overallPct = summary.overallPct
    val safeCount = summary.safeCount
    val warnCount = summary.warnCount
    val dangerCount = summary.dangerCount
    val totalBunkable = summary.totalBunkable

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = { vm.refreshAttendance() },
        modifier = modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.errorMessage != null) {
            item {
                ErrorBanner(message = state.errorMessage, onDismiss = { vm.dismissError() })
            }
        }

        // Hero Summary Card
        item {
            AttendanceSummaryCard(
                overallPct = overallPct,
                totalPresent = totalPresent,
                totalClasses = totalClasses,
                safeCount = safeCount,
                warnCount = warnCount,
                dangerCount = dangerCount,
                totalBunkable = totalBunkable,
                minPct = state.minAttendancePercent,
                lastSyncMs = state.lastAttendanceSyncMs
            )
        }

        // Settings Bar (Medical Leave toggle + Min % threshold + Term dropdown)
        item {
            AttendanceControlsCard(
                minAttendancePercent = state.minAttendancePercent,
                includeMedical = state.includeMedical,
                terms = state.attendanceTerms,
                selectedTermId = state.selectedAttendanceTermId,
                isSyncing = state.isSyncing,
                onMinChange = { vm.setMinAttendancePercent(it) },
                onMedicalChange = { vm.setIncludeMedical(it) },
                onTermSelect = { vm.selectAttendanceTerm(it) }
            )
        }

        if (state.attendanceSubjects.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No attendance records for this term yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Select another Academic Term above or tap refresh to check again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Status Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.attendanceStatusFilter == null,
                        onClick = { vm.setAttendanceStatusFilter(null) },
                        label = { Text("All (${computed.size})") }
                    )
                    FilterChip(
                        selected = state.attendanceStatusFilter == AttendanceStatus.SAFE,
                        onClick = {
                            vm.setAttendanceStatusFilter(
                                if (state.attendanceStatusFilter == AttendanceStatus.SAFE) null else AttendanceStatus.SAFE
                            )
                        },
                        label = { Text("Safe ($safeCount)") }
                    )
                    FilterChip(
                        selected = state.attendanceStatusFilter == AttendanceStatus.WARNING,
                        onClick = {
                            vm.setAttendanceStatusFilter(
                                if (state.attendanceStatusFilter == AttendanceStatus.WARNING) null else AttendanceStatus.WARNING
                            )
                        },
                        label = { Text("Borderline ($warnCount)") }
                    )
                    FilterChip(
                        selected = state.attendanceStatusFilter == AttendanceStatus.DANGER,
                        onClick = {
                            vm.setAttendanceStatusFilter(
                                if (state.attendanceStatusFilter == AttendanceStatus.DANGER) null else AttendanceStatus.DANGER
                            )
                        },
                        label = { Text("Shortage ($dangerCount)") }
                    )
                }
            }

            // Subject Cards
            items(filtered, key = { "${it.first.serialNumber}_${it.first.courseCode}_${it.first.className}" }) { (subject, metrics) ->
                val courseKey = remember(subject.courseCode, subject.courseName) {
                    gpaCourseKey(subject.courseCode, subject.courseName)
                }
                AttendanceSubjectCard(
                    subject = subject,
                    baseMetrics = metrics,
                    minAttendancePercent = state.minAttendancePercent,
                    includeMedical = state.includeMedical,
                    diff = state.attendanceDiffsByKey[courseKey]
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
    }
}

@Composable
private fun AttendanceSummaryCard(
    overallPct: Double,
    totalPresent: Int,
    totalClasses: Int,
    safeCount: Int,
    warnCount: Int,
    dangerCount: Int,
    totalBunkable: Int,
    minPct: Int,
    lastSyncMs: Long
) {
    val isMiku = LocalIsMikuTheme.current
    val accent = when {
        overallPct >= minPct + 5 -> if (isMiku) MikuBrand.Teal else Semantic.colors.success
        overallPct >= minPct -> Semantic.colors.warning
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Overall Attendance",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%%", overallPct),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "$totalPresent / $totalClasses classes attended",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = totalBunkable.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Safe bunks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatPill("Safe", safeCount.toString(), Semantic.colors.success, Modifier.weight(1f))
                MiniStatPill("Borderline", warnCount.toString(), Semantic.colors.warning, Modifier.weight(1f))
                MiniStatPill("Below $minPct%", dangerCount.toString(), MaterialTheme.colorScheme.error, Modifier.weight(1f))
            }

            if (lastSyncMs > 0L) {
                val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
                Text(
                    text = "Last synced ${fmt.format(Date(lastSyncMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniStatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceControlsCard(
    minAttendancePercent: Int,
    includeMedical: Boolean,
    terms: List<AcademicTermOption>,
    selectedTermId: String,
    isSyncing: Boolean,
    onMinChange: (Int) -> Unit,
    onMedicalChange: (Boolean) -> Unit,
    onTermSelect: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include Medical Leave (ML)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "Count approved ML towards attendance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = includeMedical, onCheckedChange = onMedicalChange)
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Target threshold", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onMinChange(minAttendancePercent - 5) },
                        enabled = minAttendancePercent > 55
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease target")
                    }
                    Text(
                        text = "$minAttendancePercent%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { onMinChange(minAttendancePercent + 5) },
                        enabled = minAttendancePercent < 95
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase target")
                    }
                }
            }

            if (terms.size > 1) {
                HorizontalDivider()
                TermSelectorDropdown(
                    terms = terms,
                    selectedTermId = selectedTermId,
                    enabled = !isSyncing,
                    onSelect = onTermSelect
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermSelectorDropdown(
    terms: List<AcademicTermOption>,
    selectedTermId: String,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = terms.firstOrNull { it.id == selectedTermId }?.label
        ?: terms.firstOrNull { it.selected }?.label
        ?: terms.firstOrNull()?.label
        ?: "Current Term"

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text("Academic Term") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            terms.forEach { term ->
                DropdownMenuItem(
                    text = { Text(term.label) },
                    onClick = {
                        expanded = false
                        if (term.id != selectedTermId) {
                            onSelect(term.id)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AttendanceSubjectCard(
    subject: AttendanceSubject,
    baseMetrics: AttendanceMetrics,
    minAttendancePercent: Int,
    includeMedical: Boolean,
    diff: AttendanceCourseDiff? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var simAttend by remember { mutableIntStateOf(0) }
    var simBunk by remember { mutableIntStateOf(0) }

    val activeMetrics = if (simAttend == 0 && simBunk == 0) {
        baseMetrics
    } else {
        computeAttendanceMetrics(
            subject = subject,
            minAttendancePercent = minAttendancePercent,
            includeMedical = includeMedical,
            extraAttend = simAttend,
            extraBunk = simBunk
        )
    }

    val statusColor = when (activeMetrics.status) {
        AttendanceStatus.SAFE -> Semantic.colors.success
        AttendanceStatus.WARNING -> Semantic.colors.warning
        AttendanceStatus.DANGER -> MaterialTheme.colorScheme.error
    }

    val badgeContainer = when (activeMetrics.status) {
        AttendanceStatus.SAFE -> Semantic.colors.success.copy(alpha = 0.14f)
        AttendanceStatus.WARNING -> Semantic.colors.warning.copy(alpha = 0.16f)
        AttendanceStatus.DANGER -> MaterialTheme.colorScheme.errorContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    val (displayCode, displayName) = remember(subject.courseCode, subject.courseName) {
                        splitCourseCodeAndName(subject.courseCode, subject.courseName)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (displayCode.isNotBlank()) {
                            Text(
                                text = displayCode,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (diff != null && diff.summaryBadge.isNotBlank()) {
                            val badgeColor = if (diff.droppedBelowTarget || diff.deltaAbsent > 0) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                            val badgeTextColor = if (diff.droppedBelowTarget || diff.deltaAbsent > 0) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeColor
                            ) {
                                Text(
                                    text = diff.summaryBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subject.faculty.isNotBlank()) {
                        Text(
                            text = subject.faculty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // AttendEase-style Bunk / Attend badge
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeContainer
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val topText = when {
                            activeMetrics.canBunk > 0 -> "Go Bunk"
                            activeMetrics.status == AttendanceStatus.DANGER -> "Attend"
                            else -> "Can Bunk"
                        }
                        val numText = when {
                            activeMetrics.canBunk > 0 -> activeMetrics.canBunk.toString()
                            activeMetrics.status == AttendanceStatus.DANGER -> activeMetrics.needToAttend.toString()
                            else -> "0"
                        }
                        val numVal = if (activeMetrics.canBunk > 0) activeMetrics.canBunk else activeMetrics.needToAttend
                        val bottomText = if (numVal == 1) "class" else "classes"

                        Text(topText, style = MaterialTheme.typography.labelSmall, color = statusColor)
                        Text(
                            numText,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor
                        )
                        Text(bottomText, style = MaterialTheme.typography.labelSmall, color = statusColor)
                    }
                }
            }

            // Progress bar + percentage row
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeMetrics.effectivePresent}/${activeMetrics.effectiveTotal} classes" +
                            if (simAttend > 0 || simBunk > 0) " (Simulated)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(Locale.US, "%.1f%%", activeMetrics.percentage),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { (activeMetrics.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider()

                    // Breakdown chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BreakdownStat("Present", subject.present)
                        BreakdownStat("Duty Leave", subject.dutyLeave)
                        BreakdownStat("Absent", subject.absent)
                        BreakdownStat("Medical", subject.medical)
                    }

                    Text(
                        text = activeMetrics.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                        fontWeight = FontWeight.Medium
                    )

                    // Interactive What-If Simulator
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "What-If Simulator",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (simAttend > 0 || simBunk > 0) {
                                    TextButton(
                                        onClick = { simAttend = 0; simBunk = 0 },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { simAttend++ },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("+1 Attend ($simAttend)", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = { simBunk++ },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("+1 Bunk ($simBunk)", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownStat(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AttendanceEmptyState(
    errorMessage: String?,
    onFetch: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_amrita_hero_logo),
                    contentDescription = "Amrita Hub Logo",
                    modifier = Modifier
                        .width(230.dp)
                        .height(178.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
            }
            Text(
                "Attendance & Bunk Calculator",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Sign in to MyAmrita to fetch your live class attendance and instantly see how many classes you can safely bunk.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (errorMessage != null) {
                Text(
                    errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = onFetch, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Fetch Attendance")
            }
            OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open MyAmrita in the secure portal browser")
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}


private data class AttendanceSummaryStats(
    val totalPresent: Int,
    val totalClasses: Int,
    val overallPct: Double,
    val safeCount: Int,
    val warnCount: Int,
    val dangerCount: Int,
    val totalBunkable: Int
)
