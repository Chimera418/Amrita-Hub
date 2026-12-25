package edu.amrita.allinone.ui.precision

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.CourseMarksGroup
import edu.amrita.allinone.model.MarkAssessment
import edu.amrita.allinone.model.MarksTier
import edu.amrita.allinone.model.formatMarksNumber
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import edu.amrita.allinone.ui.theme.PrecisionDottedDivider
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTag
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.allinone.ui.theme.dotMatrixBackground
import edu.amrita.allinone.ui.theme.glassSurface
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrecisionMarksScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
    val groups = state.courseMarksGroups

    if (groups.isEmpty() && state.marksTerms.isEmpty() && !state.isSyncing) {
        PrecisionEmptyPortalState(
            title = "No marks synced yet",
            subtitle = state.errorMessage ?: "Sign in to MyAmrita once to fetch and aggregate your course marks across all semesters.",
            primaryLabel = "Sync Marks",
            secondaryLabel = "Sign in via SSO",
            onPrimary = { vm.refreshMarks() },
            onSecondary = { vm.openInteractiveLogin(SyncTarget.MARKS) },
            modifier = modifier
        )
        return
    }

    val filtered = remember(groups, state.marksTierFilter, state.marksSearch) {
        val q = state.marksSearch.trim().lowercase(Locale.ROOT)
        groups.filter { g ->
            val matchTier = state.marksTierFilter == null || g.tier == state.marksTierFilter
            val matchQuery = q.isEmpty() ||
                g.courseCode.lowercase(Locale.ROOT).contains(q) ||
                g.courseName.lowercase(Locale.ROOT).contains(q)
            matchTier && matchQuery
        }
    }

    val totalObtained = remember(groups) { groups.sumOf { it.totalObtained } }
    val totalMax = remember(groups) { groups.sumOf { it.totalMax } }
    val overallPct = if (totalMax > 0.0) (totalObtained / totalMax) * 100.0 else 0.0
    val totalAssessments = remember(groups) { groups.sumOf { it.assessments.size } }

    var editingGroup by remember { mutableStateOf<CourseMarksGroup?>(null) }

    editingGroup?.let { group ->
        PrecisionCountOutOfDialog(
            group = group,
            onDismiss = { editingGroup = null },
            onSave = { key, value -> vm.updateAssessmentTargetMax(key, value) },
            onResetCourse = {
                vm.resetCourseMaxMarks(group.courseCode)
                editingGroup = null
            }
        )
    }

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = { vm.refreshMarks() },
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

            // Soft-Glass 3-Column Summary Card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .glassSurface(p, PrecisionRadii.Card)
                        .dotMatrixBackground(p.dotColor)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Weighted Avg", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        Text(
                            text = String.format(Locale.US, "%.1f%%", overallPct),
                            style = PrecisionType.DotLg,
                            color = p.onSurface
                        )
                    }
                    Box(modifier = Modifier.width(0.75.dp).fillMaxHeight().background(p.outline))
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Courses", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        Text(
                            text = String.format(Locale.US, "%02d", groups.size),
                            style = PrecisionType.DotLg,
                            color = p.onSurface
                        )
                    }
                    Box(modifier = Modifier.width(0.75.dp).fillMaxHeight().background(p.outline))
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Graded", style = PrecisionType.BodySm, color = p.onSurfaceMuted)
                        Text(
                            text = String.format(Locale.US, "%02d", totalAssessments),
                            style = PrecisionType.DotLg,
                            color = p.onSurface
                        )
                    }
                }
            }

            // Tier Filter Strip
            if (groups.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrecisionFilterTab(
                            label = "All",
                            selected = state.marksTierFilter == null,
                            onClick = { vm.setMarksTierFilter(null) },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "≥90%",
                            selected = state.marksTierFilter == MarksTier.EXCELLENT,
                            onClick = {
                                vm.setMarksTierFilter(
                                    if (state.marksTierFilter == MarksTier.EXCELLENT) null else MarksTier.EXCELLENT
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "75–89",
                            selected = state.marksTierFilter == MarksTier.GOOD,
                            onClick = {
                                vm.setMarksTierFilter(
                                    if (state.marksTierFilter == MarksTier.GOOD) null else MarksTier.GOOD
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "60–74",
                            selected = state.marksTierFilter == MarksTier.AVERAGE,
                            onClick = {
                                vm.setMarksTierFilter(
                                    if (state.marksTierFilter == MarksTier.AVERAGE) null else MarksTier.AVERAGE
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrecisionFilterTab(
                            label = "<60%",
                            selected = state.marksTierFilter == MarksTier.NEEDS_ATTENTION,
                            onClick = {
                                vm.setMarksTierFilter(
                                    if (state.marksTierFilter == MarksTier.NEEDS_ATTENTION) null else MarksTier.NEEDS_ATTENTION
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Course-Grouped Ledger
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
                            text = if (groups.isEmpty()) "NO MARKS PUBLISHED FOR THIS TERM YET" else "NO COURSES MATCH FILTER",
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
                        filtered.forEachIndexed { idx, group ->
                            if (idx > 0) {
                                PrecisionDottedDivider()
                            }
                            val expanded = group.courseCode in state.expandedCourseCodes
                            PrecisionCourseMarksRow(
                                group = group,
                                expanded = expanded,
                                onToggle = { vm.toggleCourseExpanded(group.courseCode) },
                                onEditWeights = { editingGroup = group },
                                onResetWeights = { vm.resetCourseMaxMarks(group.courseCode) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionCourseMarksRow(
    group: CourseMarksGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEditWeights: () -> Unit,
    onResetWeights: () -> Unit
) {
    val p = PrecisionTheme.colors
    val dotColor = when (group.tier) {
        MarksTier.EXCELLENT -> p.secondary
        MarksTier.GOOD -> p.safe
        MarksTier.AVERAGE -> p.warning
        MarksTier.NEEDS_ATTENTION -> p.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .background(dotColor)
                    )
                    Text(
                        text = group.courseCode.uppercase(Locale.ROOT),
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                    when (group.tier) {
                        MarksTier.EXCELLENT -> PrecisionTag(
                            text = "≥90%",
                            containerColor = p.safe.copy(alpha = 0.14f),
                            contentColor = p.safe,
                            borderColor = p.safe.copy(alpha = 0.35f)
                        )
                        MarksTier.GOOD -> PrecisionTag(
                            text = "75–89%",
                            containerColor = p.primaryTint,
                            contentColor = p.primary,
                            borderColor = p.primary.copy(alpha = 0.35f)
                        )
                        MarksTier.AVERAGE -> PrecisionTag(
                            text = "60–74%",
                            containerColor = p.warning.copy(alpha = 0.14f),
                            contentColor = p.warning,
                            borderColor = p.warning.copy(alpha = 0.35f)
                        )
                        MarksTier.NEEDS_ATTENTION -> PrecisionTag(
                            text = "<60%",
                            containerColor = p.error.copy(alpha = 0.14f),
                            contentColor = p.error,
                            borderColor = p.error.copy(alpha = 0.35f)
                        )
                    }
                }
                Text(
                    text = group.courseName.ifBlank { group.courseCode },
                    style = PrecisionType.HeadlineMd,
                    color = p.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "%.1f%%", group.percentage),
                    style = PrecisionType.DotLg,
                    color = if (group.tier == MarksTier.AVERAGE) p.warning else p.onSurface
                )
                Text(
                    text = "${formatMarksNumber(group.totalObtained)} / ${formatMarksNumber(group.totalMax)}",
                    style = PrecisionType.MonoXs,
                    color = p.onSurfaceMuted
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Recessed Inner Rounded Ledger (14dp corners — never pill-clipped!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PrecisionRadii.Inner)
                        .background(p.surfaceRecessed)
                        .border(1.dp, p.outline, PrecisionRadii.Inner)
                ) {
                    group.assessments.forEachIndexed { i, item ->
                        if (i > 0) PrecisionDottedDivider()
                        PrecisionAssessmentLine(item)
                    }
                }

                // Footer actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceRecessed)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .clickable(onClick = onEditWeights)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = p.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Count Out Of",
                            style = PrecisionType.MonoXs,
                            color = p.onSurface
                        )
                    }
                    if (group.hasCustomMax) {
                        Text(
                            text = "Reset",
                            style = PrecisionType.MonoXs,
                            color = p.error,
                            modifier = Modifier
                                .clickable(onClick = onResetWeights)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionAssessmentLine(item: MarkAssessment) {
    val p = PrecisionTheme.colors
    val label = item.examName.ifBlank { item.component }.ifBlank { "Assessment" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = PrecisionType.BodySm,
                color = p.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (item.midsemAutoConverted) {
                Box(
                    modifier = Modifier
                        .clip(PrecisionRadii.Track)
                        .background(p.surface)
                        .border(1.dp, p.outline, PrecisionRadii.Track)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Scaled /50 → /20",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                }
            } else if (item.isCustomized) {
                Box(
                    modifier = Modifier
                        .clip(PrecisionRadii.Track)
                        .background(p.primaryTint)
                        .border(1.dp, p.primary, PrecisionRadii.Track)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CUSTOM",
                        style = PrecisionType.MonoXs,
                        color = p.primary
                    )
                }
            }
        }

        Text(
            text = "${formatMarksNumber(item.scaledObtained)} / ${formatMarksNumber(item.targetMaxMarks)}",
            style = PrecisionType.MonoSm,
            color = p.onSurface
        )
    }
}

@Composable
private fun PrecisionCountOutOfDialog(
    group: CourseMarksGroup,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit,
    onResetCourse: () -> Unit
) {
    val edits = remember(group) {
        group.assessments.associate { it.storageKey to mutableStateOf(formatMarksNumber(it.targetMaxMarks)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Count Out Of · ${group.courseCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                group.assessments.forEach { a ->
                    val state = edits[a.storageKey]!!
                    val title = a.examName.ifBlank { a.component }.ifBlank { "Assessment" }
                    OutlinedTextField(
                        value = state.value,
                        onValueChange = { state.value = it },
                        label = { Text("$title (base /${formatMarksNumber(a.baseMaxMarks)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                group.assessments.forEach { a ->
                    val v = edits[a.storageKey]?.value?.trim()?.toDoubleOrNull()
                    if (v != null && v > 0.0) {
                        onSave(a.storageKey, v)
                    }
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (group.hasCustomMax) {
                    TextButton(onClick = onResetCourse) { Text("Reset") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
