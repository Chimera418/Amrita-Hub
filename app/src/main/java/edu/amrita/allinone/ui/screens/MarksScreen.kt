package edu.amrita.allinone.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import edu.amrita.allinone.ui.theme.LocalIsMikuTheme
import edu.amrita.allinone.ui.theme.MikuBrand
import edu.amrita.feedbackautomater.R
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.CourseMarksGroup
import edu.amrita.allinone.model.MarkAssessment
import edu.amrita.allinone.model.MarksTier
import edu.amrita.allinone.model.formatMarksNumber
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.SyncTarget
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun tierColor(tier: MarksTier): Color = when (tier) {
    MarksTier.EXCELLENT -> Color(0xFF28A745)
    MarksTier.GOOD -> Color(0xFF1976D2)
    MarksTier.AVERAGE -> Color(0xFFE08E00)
    MarksTier.NEEDS_ATTENTION -> Color(0xFFDC3545)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
    val groups = state.courseMarksGroups

    if (groups.isEmpty() && state.marksTerms.isEmpty() && !state.isSyncing) {
        MarksEmptyState(
            errorMessage = state.errorMessage,
            onFetch = { vm.refreshMarks() },
            onSignIn = { vm.openInteractiveLogin(SyncTarget.MARKS) },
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

    val summary = remember(groups) {
        val obtained = groups.sumOf { it.totalObtained }
        val max = groups.sumOf { it.totalMax }
        val pct = if (max > 0.0) (obtained / max) * 100.0 else 0.0
        MarksSummaryStats(
            totalObtained = obtained,
            totalMax = max,
            overallPct = pct,
            anyCustomMax = groups.any { it.hasCustomMax },
            excellentCount = groups.count { it.tier == MarksTier.EXCELLENT },
            goodCount = groups.count { it.tier == MarksTier.GOOD },
            avgCount = groups.count { it.tier == MarksTier.AVERAGE },
            lowCount = groups.count { it.tier == MarksTier.NEEDS_ATTENTION }
        )
    }
    val totalObtained = summary.totalObtained
    val totalMax = summary.totalMax
    val overallPct = summary.overallPct
    val anyCustomMax = summary.anyCustomMax
    val excellentCount = summary.excellentCount
    val goodCount = summary.goodCount
    val avgCount = summary.avgCount
    val lowCount = summary.lowCount

    PullToRefreshBox(
        isRefreshing = state.isSyncing,
        onRefresh = { vm.refreshMarks() },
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

        // Summary Card
        item {
            MarksSummaryCard(
                overallPct = overallPct,
                totalObtained = totalObtained,
                totalMax = totalMax,
                courseCount = groups.size,
                anyCustomMax = anyCustomMax,
                lastSyncMs = state.lastMarksSyncMs,
                onResetAll = { vm.resetAllMaxMarks() }
            )
        }

        // Academic Term Selector (if available)
        if (state.marksTerms.size > 1) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Box(modifier = Modifier.padding(12.dp)) {
                        TermSelectorDropdown(
                            terms = state.marksTerms,
                            selectedTermId = state.selectedMarksTermId,
                            enabled = !state.isSyncing,
                            onSelect = { vm.selectMarksTerm(it) }
                        )
                    }
                }
            }
        }

        if (groups.isEmpty()) {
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
                            text = "No marks published for this term yet",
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
            // Tier Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.marksTierFilter == null,
                        onClick = { vm.setMarksTierFilter(null) },
                        label = { Text("All (${groups.size})") }
                    )
                    FilterChip(
                        selected = state.marksTierFilter == MarksTier.EXCELLENT,
                        onClick = {
                            vm.setMarksTierFilter(
                                if (state.marksTierFilter == MarksTier.EXCELLENT) null else MarksTier.EXCELLENT
                            )
                        },
                        label = { Text("\u226590% ($excellentCount)") }
                    )
                    FilterChip(
                        selected = state.marksTierFilter == MarksTier.GOOD,
                        onClick = {
                            vm.setMarksTierFilter(
                                if (state.marksTierFilter == MarksTier.GOOD) null else MarksTier.GOOD
                            )
                        },
                        label = { Text("75\u201389% ($goodCount)") }
                    )
                    FilterChip(
                        selected = state.marksTierFilter == MarksTier.AVERAGE,
                        onClick = {
                            vm.setMarksTierFilter(
                                if (state.marksTierFilter == MarksTier.AVERAGE) null else MarksTier.AVERAGE
                            )
                        },
                        label = { Text("60\u201374% ($avgCount)") }
                    )
                    FilterChip(
                        selected = state.marksTierFilter == MarksTier.NEEDS_ATTENTION,
                        onClick = {
                            vm.setMarksTierFilter(
                                if (state.marksTierFilter == MarksTier.NEEDS_ATTENTION) null else MarksTier.NEEDS_ATTENTION
                            )
                        },
                        label = { Text("<60% ($lowCount)") }
                    )
                }
            }

            // Course Cards
            items(filtered, key = { it.courseCode }) { group ->
                CourseMarksCard(
                    group = group,
                    expanded = group.courseCode in state.expandedCourseCodes,
                    hasNewMarks = group.courseCode.trim().uppercase(Locale.ROOT) in state.newMarkCourseCodes,
                    onToggleExpand = { vm.toggleCourseExpanded(group.courseCode) },
                    onUpdateTargetMax = { storageKey, newMax -> vm.updateAssessmentTargetMax(storageKey, newMax) },
                    onResetCourse = { vm.resetCourseMaxMarks(group.courseCode) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
    }
}

@Composable
private fun MarksSummaryCard(
    overallPct: Double,
    totalObtained: Double,
    totalMax: Double,
    courseCount: Int,
    anyCustomMax: Boolean,
    lastSyncMs: Long,
    onResetAll: () -> Unit
) {
    val isMiku = LocalIsMikuTheme.current
    val tier = MarksTier.fromPercentage(overallPct)
    val accent = if (isMiku && tier == MarksTier.EXCELLENT) MikuBrand.Teal else tierColor(tier)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Aggregated Marks ($courseCount courses)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        String.format(Locale.US, "%.2f%%", overallPct),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        "${String.format(Locale.US, "%.2f", totalObtained)} / ${formatMarksNumber(totalMax)} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (anyCustomMax) {
                    TextButton(onClick = onResetAll) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset all")
                    }
                }
            }

            Text(
                "Tap any course to inspect assessments and customize \"Count Out Of\" max marks (Midsem /50 auto-scales to /20 for non-ADM courses).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (lastSyncMs > 0L) {
                val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
                Text(
                    "Last synced ${fmt.format(Date(lastSyncMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CourseMarksCard(
    group: CourseMarksGroup,
    expanded: Boolean,
    hasNewMarks: Boolean = false,
    onToggleExpand: () -> Unit,
    onUpdateTargetMax: (storageKey: String, newMax: Double) -> Unit,
    onResetCourse: () -> Unit
) {
    val accent = tierColor(group.tier)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand),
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
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = group.courseCode,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        if (hasNewMarks) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "NEW",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = group.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.2f", group.totalObtained)} / ${formatMarksNumber(group.totalMax)}  \u2022  ${group.assessments.size} item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f%%", group.percentage),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (group.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Assessment Breakdown",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (group.hasCustomMax) {
                            TextButton(
                                onClick = onResetCourse,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Reset max", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    group.assessments.forEach { assessment ->
                        AssessmentRow(
                            assessment = assessment,
                            onUpdateTargetMax = { newMax ->
                                onUpdateTargetMax(assessment.storageKey, newMax)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssessmentRow(
    assessment: MarkAssessment,
    onUpdateTargetMax: (Double) -> Unit
) {
    var maxText by remember(assessment.storageKey) {
        mutableStateOf(formatMarksNumber(assessment.targetMaxMarks))
    }

    // Keep text field synced if user hits Reset
    LaunchedEffect(assessment.targetMaxMarks) {
        val currentParsed = maxText.toDoubleOrNull()
        if (currentParsed == null || kotlin.math.abs(currentParsed - assessment.targetMaxMarks) > 0.005) {
            maxText = formatMarksNumber(assessment.targetMaxMarks)
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = assessment.examName.ifBlank { assessment.component },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                if (assessment.component.isNotBlank() && assessment.component != assessment.examName) {
                    Text(
                        text = assessment.component,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Scaled: ${String.format(Locale.US, "%.2f", assessment.scaledObtained)} / ${formatMarksNumber(assessment.targetMaxMarks)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (assessment.midsemAutoConverted || assessment.isCustomized) {
                    Text(
                        text = buildString {
                            append("Portal: ${formatMarksNumber(assessment.portalMarks)}/${formatMarksNumber(assessment.portalMax)}")
                            if (assessment.midsemAutoConverted) append(" \u2022 Midsem \u2192 20")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = maxText,
                onValueChange = { raw ->
                    maxText = raw
                    val parsed = raw.trim().toDoubleOrNull()
                    if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                        onUpdateTargetMax(parsed)
                    }
                },
                label = { Text("Out of", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(88.dp)
            )
        }
    }
}

@Composable
private fun MarksEmptyState(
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
                "Marks Aggregator",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Sign in to MyAmrita to fetch your marks, group them by course, auto-scale Midsems, and customize \"Count Out Of\" weights.",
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
                Text("Fetch Marks")
            }
            OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open MyAmrita in the secure portal browser")
            }
        }
    }
}


private data class MarksSummaryStats(
    val totalObtained: Double,
    val totalMax: Double,
    val overallPct: Double,
    val anyCustomMax: Boolean,
    val excellentCount: Int,
    val goodCount: Int,
    val avgCount: Int,
    val lowCount: Int
)
