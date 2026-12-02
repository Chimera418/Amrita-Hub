package edu.amrita.allinone.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.model.AmritaGrade
import edu.amrita.allinone.model.GpaCourseEntry
import edu.amrita.allinone.model.GpaSummary
import edu.amrita.allinone.model.buildGpaEntriesForTerm
import edu.amrita.allinone.model.computeGpaSummary
import edu.amrita.allinone.model.formatCredits
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.theme.LocalIsMikuTheme
import edu.amrita.allinone.ui.theme.MikuBrand
import edu.amrita.feedbackautomater.ui.theme.Semantic
import java.util.Locale

@Composable
fun GpaCalculatorScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
    val activeTermId = state.selectedGpaTermId.ifBlank {
        state.selectedAttendanceTermId.ifBlank {
            state.attendanceTerms.firstOrNull { it.selected }?.id
                ?: state.attendanceTerms.firstOrNull()?.id
                ?: "default"
        }
    }

    val termSubjects = remember(state.attendanceByTerm, state.attendanceSubjects, activeTermId) {
        state.attendanceByTerm[activeTermId] ?: state.attendanceSubjects
    }
    val termCustomCourses = remember(state.gpaCustomCoursesByTerm, activeTermId) {
        state.gpaCustomCoursesByTerm[activeTermId].orEmpty()
    }
    val termGrades = remember(state.gpaGradesByTerm, activeTermId) {
        state.gpaGradesByTerm[activeTermId].orEmpty()
    }

    val entries = remember(termSubjects, termCustomCourses, state.gpaCourseCredits, termGrades) {
        buildGpaEntriesForTerm(
            attendanceSubjects = termSubjects,
            customCourses = termCustomCourses,
            savedCredits = state.gpaCourseCredits,
            savedGrades = termGrades
        )
    }

    // Aggregate across all graded terms when no previous CGPA/credits are manually entered
    val allTermTotals = remember(
        state.attendanceByTerm,
        state.attendanceSubjects,
        state.gpaCustomCoursesByTerm,
        state.gpaCourseCredits,
        state.gpaGradesByTerm,
        activeTermId
    ) {
        val termIds = linkedSetOf<String>()
        termIds.addAll(state.attendanceByTerm.keys)
        termIds.addAll(state.gpaGradesByTerm.keys)
        termIds.addAll(state.gpaCustomCoursesByTerm.keys)
        termIds.add(activeTermId)

        termIds.mapNotNull { tid ->
            val subjs = state.attendanceByTerm[tid]
                ?: if (tid == activeTermId) state.attendanceSubjects else emptyList()
            val customs = state.gpaCustomCoursesByTerm[tid].orEmpty()
            val grades = state.gpaGradesByTerm[tid].orEmpty()
            val termEntries = buildGpaEntriesForTerm(subjs, customs, state.gpaCourseCredits, grades)
            var creds = 0.0
            var weighted = 0.0
            termEntries.forEach { e ->
                if (e.grade != null && e.credits > 0.0) {
                    creds += e.credits
                    weighted += e.credits * e.grade.points
                }
            }
            if (creds > 0.0) creds to weighted else null
        }
    }

    val summary = remember(entries, state.gpaPreviousCgpa, state.gpaPreviousCredits, allTermTotals) {
        computeGpaSummary(
            currentEntries = entries,
            previousCgpa = state.gpaPreviousCgpa.toDoubleOrNull(),
            previousCredits = state.gpaPreviousCredits.toDoubleOrNull(),
            allTermSummaries = allTermTotals
        )
    }

    var showAddCourseDialog by rememberSaveable { mutableStateOf(false) }
    var showGradeScale by rememberSaveable { mutableStateOf(false) }
    var showCgpaInputs by rememberSaveable { mutableStateOf(false) }

    if (showAddCourseDialog) {
        AddCustomCourseDialog(
            onDismiss = { showAddCourseDialog = false },
            onAdd = { code, name, credits ->
                vm.addCustomGpaCourse(activeTermId, code, name, credits)
                showAddCourseDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero SGPA / CGPA Card
        item {
            GpaHeroCard(summary = summary)
        }

        // Term selector + Previous CGPA / Credits (collapsible)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.attendanceTerms.size > 1) {
                        TermSelectorDropdown(
                            terms = state.attendanceTerms,
                            selectedTermId = activeTermId,
                            enabled = !state.isSyncing,
                            onSelect = { vm.selectGpaTerm(it) }
                        )
                        HorizontalDivider()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Previous Semesters (for CGPA)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (summary.usesPreviousInputs) {
                                    "Prev CGPA ${state.gpaPreviousCgpa} • ${state.gpaPreviousCredits} credits"
                                } else {
                                    "Optional — enter prior CGPA & credits, or grade multiple terms"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showCgpaInputs = !showCgpaInputs }) {
                            Icon(
                                imageVector = if (showCgpaInputs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle previous CGPA inputs"
                            )
                        }
                    }

                    AnimatedVisibility(visible = showCgpaInputs) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.gpaPreviousCgpa,
                                    onValueChange = { vm.setGpaPreviousCgpa(it) },
                                    label = { Text("Previous CGPA") },
                                    placeholder = { Text("e.g. 8.45") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = state.gpaPreviousCredits,
                                    onValueChange = { vm.setGpaPreviousCredits(it) },
                                    label = { Text("Prev Credits") },
                                    placeholder = { Text("e.g. 64") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (state.gpaPreviousCgpa.isNotBlank() || state.gpaPreviousCredits.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        vm.setGpaPreviousCgpa("")
                                        vm.setGpaPreviousCredits("")
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("Clear previous CGPA")
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showGradeScale = !showGradeScale },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Amrita Bengaluru Grade Scale")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (termGrades.isNotEmpty()) {
                                TextButton(
                                    onClick = { vm.clearGpaGradesForTerm(activeTermId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                            TextButton(
                                onClick = { showAddCourseDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Course")
                            }
                        }
                    }

                    AnimatedVisibility(visible = showGradeScale) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = AmritaGrade.entries.joinToString("  •  ") { grade ->
                                    val pts = if (grade.points % 1.0 == 0.0) grade.points.toInt().toString()
                                    else String.format(Locale.US, "%.1f", grade.points)
                                    "${grade.label}: $pts"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (entries.isEmpty()) {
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No subjects loaded yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Sync your Attendance to auto-load your semester courses, or add courses manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { vm.refreshAttendance() },
                                enabled = !state.isSyncing,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Attendance")
                            }
                            OutlinedButton(
                                onClick = { showAddCourseDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Course")
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Courses (${entries.size}) — credits & grades save automatically",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            items(entries, key = { "${activeTermId}_${it.courseKey}" }) { entry ->
                GpaCourseCard(
                    entry = entry,
                    onCreditsChange = { newCredits -> vm.setGpaCourseCredits(entry.courseKey, newCredits) },
                    onGradeSelect = { grade -> vm.setGpaCourseGrade(activeTermId, entry.courseKey, grade) },
                    onDeleteCustom = if (entry.isCustom) {
                        { vm.removeCustomGpaCourse(activeTermId, entry.courseKey) }
                    } else null
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GpaHeroCard(summary: GpaSummary) {
    val isMiku = LocalIsMikuTheme.current
    val sgpaColor = when {
        summary.semesterCredits == 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
        summary.sgpa >= 8.5 -> if (isMiku) MikuBrand.Teal else Semantic.colors.success
        summary.sgpa >= 7.0 -> MaterialTheme.colorScheme.primary
        summary.sgpa >= 5.5 -> Semantic.colors.warning
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = if (isMiku) BorderStroke(
            1.5.dp,
            Brush.linearGradient(listOf(MikuBrand.Teal, MikuBrand.MagentaBright))
        ) else null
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
                        text = "Semester SGPA",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (summary.semesterCredits > 0.0) String.format(Locale.US, "%.2f", summary.sgpa) else "—",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = sgpaColor
                    )
                    Text(
                        text = "${summary.gradedCourseCount}/${summary.totalCourseCount} courses graded • ${formatCredits(summary.semesterCredits)} cr",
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
                            text = if (summary.cumulativeCredits > 0.0) String.format(Locale.US, "%.2f", summary.cgpa) else "—",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "CGPA (${formatCredits(summary.cumulativeCredits)} cr)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpaCourseCard(
    entry: GpaCourseEntry,
    onCreditsChange: (Double) -> Unit,
    onGradeSelect: (AmritaGrade?) -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    var creditMenuExpanded by remember { mutableStateOf(false) }
    val creditPresets = listOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0)

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    if (entry.courseCode.isNotBlank()) {
                        Text(
                            text = entry.courseCode,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = entry.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Credits stepper + quick dropdown for half-credits / 0-credit audit courses
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onCreditsChange((entry.credits - 1.0).coerceAtLeast(0.0)) },
                        enabled = entry.credits > 0.0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease credits", modifier = Modifier.size(18.dp))
                    }

                    Box {
                        Surface(
                            onClick = { creditMenuExpanded = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "${formatCredits(entry.credits)} cr",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (entry.credits == 0.0) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = creditMenuExpanded,
                            onDismissRequest = { creditMenuExpanded = false }
                        ) {
                            creditPresets.forEach { preset ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (preset == 0.0) "0 cr (Exclude / Audit)"
                                            else "${formatCredits(preset)} credits"
                                        )
                                    },
                                    onClick = {
                                        creditMenuExpanded = false
                                        onCreditsChange(preset)
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onCreditsChange((entry.credits + 1.0).coerceAtMost(12.0)) },
                        enabled = entry.credits < 12.0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase credits", modifier = Modifier.size(18.dp))
                    }

                    if (onDeleteCustom != null) {
                        IconButton(onClick = onDeleteCustom, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove custom course",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Horizontal scrollable grade selector chips (tap again to unselect)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AmritaGrade.entries.forEach { grade ->
                    val selected = entry.grade == grade
                    FilterChip(
                        selected = selected,
                        onClick = { onGradeSelect(if (selected) null else grade) },
                        label = {
                            Text(
                                text = grade.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddCustomCourseDialog(
    onDismiss: () -> Unit,
    onAdd: (code: String, name: String, credits: Double) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var creditsText by remember { mutableStateOf("3") }
    val parsedCredits = creditsText.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..12.0 }
    val canSave = (name.isNotBlank() || code.isNotBlank()) && parsedCredits != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Course") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Course Code (optional)") },
                    placeholder = { Text("e.g. 23CSE301") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Course Name") },
                    placeholder = { Text("e.g. Open Elective") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { creditsText = it },
                    label = { Text("Credits") },
                    placeholder = { Text("e.g. 3 or 1.5") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(code.trim(), name.trim(), parsedCredits ?: 3.0) },
                enabled = canSave
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
