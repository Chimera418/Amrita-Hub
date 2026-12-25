package edu.amrita.allinone.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TrackChanges
import edu.amrita.allinone.data.CourseCatalog
import edu.amrita.allinone.model.AmritaGrade
import edu.amrita.allinone.model.AumsSemesterRecord
import edu.amrita.allinone.model.GpaCourseEntry
import edu.amrita.allinone.model.GpaSummary
import edu.amrita.allinone.model.buildGpaEntriesForTerm
import edu.amrita.allinone.model.computeGpaSummary
import edu.amrita.allinone.model.computeTargetCgpaPlan
import edu.amrita.allinone.model.formatCredits
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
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
    var showGradeScaleDialog by rememberSaveable { mutableStateOf(false) }
    var showPrevCgpaDialog by rememberSaveable { mutableStateOf(false) }
    var showTargetCgpaDialog by rememberSaveable { mutableStateOf(false) }

    if (showAddCourseDialog) {
        AddCustomCourseDialog(
            onDismiss = { showAddCourseDialog = false },
            onAdd = { code, name, credits ->
                vm.addCustomGpaCourse(activeTermId, code, name, credits)
                showAddCourseDialog = false
            }
        )
    }

    if (showGradeScaleDialog) {
        GradeScaleDialog(onDismiss = { showGradeScaleDialog = false })
    }

    if (showTargetCgpaDialog) {
        TargetCgpaSolverDialog(
            baseCgpa = state.gpaPreviousCgpa.toDoubleOrNull() ?: summary.cgpa,
            baseCredits = state.gpaPreviousCredits.toDoubleOrNull() ?: summary.cumulativeCredits,
            defaultNextSemCredits = if (summary.semesterCredits > 0.0) formatCredits(summary.semesterCredits) else "22",
            onDismiss = { showTargetCgpaDialog = false }
        )
    }

    if (showPrevCgpaDialog) {
        PreviousCgpaDialog(
            initialCgpa = state.gpaPreviousCgpa,
            initialCredits = state.gpaPreviousCredits,
            onDismiss = { showPrevCgpaDialog = false },
            onSave = { cgpa, creds ->
                vm.setGpaPreviousCgpa(cgpa)
                vm.setGpaPreviousCredits(creds)
                showPrevCgpaDialog = false
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact SGPA / CGPA Summary Header
            item {
                GpaSummaryCard(summary = summary)
            }

            // Term Selector (only if multiple terms exist)
            if (state.attendanceTerms.size > 1) {
                item {
                    TermSelectorDropdown(
                        terms = state.attendanceTerms,
                        selectedTermId = activeTermId,
                        enabled = !state.isSyncing,
                        onSelect = { vm.selectGpaTerm(it) }
                    )
                }
            }

            // Single-line quick action chips (never wrap or clip)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasPrev = summary.usesPreviousInputs
                    AssistChip(
                        onClick = { showPrevCgpaDialog = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                text = if (hasPrev) {
                                    "Prev: ${state.gpaPreviousCgpa} (${state.gpaPreviousCredits} cr)"
                                } else {
                                    "Previous CGPA"
                                },
                                maxLines = 1
                            )
                        },
                        colors = if (hasPrev) {
                            AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else {
                            AssistChipDefaults.assistChipColors()
                        }
                    )

                    AssistChip(
                        onClick = { vm.syncAumsBengaluru() },
                        enabled = !state.isSyncing,
                        leadingIcon = {
                            Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                text = if (state.aumsSnapshot.isEmpty) "Sync AUMS (BLR)" else "AUMS (${state.aumsSnapshot.semesters.size} sem)",
                                maxLines = 1
                            )
                        },
                        colors = if (!state.aumsSnapshot.isEmpty) {
                            AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            AssistChipDefaults.assistChipColors()
                        }
                    )

                    AssistChip(
                        onClick = { showTargetCgpaDialog = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.TrackChanges, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Target CGPA", maxLines = 1) }
                    )

                    AssistChip(
                        onClick = { showGradeScaleDialog = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Grade Scale", maxLines = 1) }
                    )

                    if (termGrades.isNotEmpty()) {
                        AssistChip(
                            onClick = { vm.clearGpaGradesForTerm(activeTermId) },
                            leadingIcon = {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Reset", maxLines = 1) }
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "No courses loaded",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Sync Attendance to pull your semester courses automatically, or tap + to add one.",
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
                                    Text("Sync")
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Courses (${entries.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Credits & grades auto-save",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(entries, key = { "${activeTermId}_${it.courseKey}" }) { entry ->
                    GpaCourseRowCard(
                        entry = entry,
                        onCreditsChange = { newCredits -> vm.setGpaCourseCredits(entry.courseKey, newCredits) },
                        onGradeSelect = { grade -> vm.setGpaCourseGrade(activeTermId, entry.courseKey, grade) },
                        onDeleteCustom = if (entry.isCustom) {
                            { vm.removeCustomGpaCourse(activeTermId, entry.courseKey) }
                        } else null
                    )
                }
            }

            // AUMS Bengaluru Records Card
            item {
                M3AumsBengaluruCard(state = state, vm = vm)
            }
        }

        FloatingActionButton(
            onClick = { showAddCourseDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add custom course")
        }
    }
}

@Composable
private fun GpaSummaryCard(summary: GpaSummary) {
    val sgpaColor = when {
        summary.semesterCredits == 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
        summary.sgpa >= 8.5 -> Semantic.colors.success
        summary.sgpa >= 7.0 -> MaterialTheme.colorScheme.primary
        summary.sgpa >= 5.5 -> Semantic.colors.warning
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SGPA",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (summary.semesterCredits > 0.0) String.format(Locale.US, "%.2f", summary.sgpa) else "—",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = sgpaColor
                    )
                    Text(
                        text = "${formatCredits(summary.semesterCredits)} credits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(54.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CGPA",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (summary.cumulativeCredits > 0.0) String.format(Locale.US, "%.2f", summary.cgpa) else "—",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${formatCredits(summary.cumulativeCredits)} total cr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = "${summary.gradedCourseCount} of ${summary.totalCourseCount} courses graded",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GpaCourseRowCard(
    entry: GpaCourseEntry,
    onCreditsChange: (Double) -> Unit,
    onGradeSelect: (AmritaGrade?) -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    var creditMenuExpanded by remember { mutableStateOf(false) }
    var gradeMenuExpanded by remember { mutableStateOf(false) }
    val creditPresets = listOf(0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (entry.courseCode.isNotBlank()) {
                    Text(
                        text = entry.courseCode,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = entry.courseName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Inline Credits Pill
            Box {
                Surface(
                    onClick = { creditMenuExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatCredits(entry.credits)} cr",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (entry.credits == 0.0) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Select credits",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(
                    expanded = creditMenuExpanded,
                    onDismissRequest = { creditMenuExpanded = false }
                ) {
                    creditPresets.forEach { preset ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (preset == 0.0) "0 cr (Exclude)"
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

            // Inline Grade Dropdown Pill
            Box {
                val hasGrade = entry.grade != null
                Surface(
                    onClick = { gradeMenuExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasGrade) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = if (hasGrade) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    else null
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.grade?.label ?: "Grade",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (hasGrade) FontWeight.Bold else FontWeight.Medium,
                            color = if (hasGrade) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Select grade",
                            modifier = Modifier.size(16.dp),
                            tint = if (hasGrade) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(
                    expanded = gradeMenuExpanded,
                    onDismissRequest = { gradeMenuExpanded = false }
                ) {
                    if (hasGrade) {
                        DropdownMenuItem(
                            text = { Text("Clear grade", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                gradeMenuExpanded = false
                                onGradeSelect(null)
                            }
                        )
                        HorizontalDivider()
                    }
                    AmritaGrade.entries.forEach { grade ->
                        val pts = if (grade.points % 1.0 == 0.0) grade.points.toInt().toString()
                        else String.format(Locale.US, "%.1f", grade.points)
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${grade.label}  (${grade.description})",
                                        fontWeight = if (entry.grade == grade) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = pts,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            },
                            onClick = {
                                gradeMenuExpanded = false
                                onGradeSelect(grade)
                            }
                        )
                    }
                }
            }

            if (onDeleteCustom != null) {
                IconButton(onClick = onDeleteCustom, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove custom course",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviousCgpaDialog(
    initialCgpa: String,
    initialCredits: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var cgpa by remember { mutableStateOf(initialCgpa) }
    var credits by remember { mutableStateOf(initialCredits) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Previous Semesters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your CGPA and completed credits before this semester to compute cumulative CGPA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = cgpa,
                    onValueChange = { cgpa = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                    label = { Text("Previous CGPA") },
                    placeholder = { Text("e.g. 8.52") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = credits,
                    onValueChange = { credits = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                    label = { Text("Completed Credits") },
                    placeholder = { Text("e.g. 120") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(cgpa, credits) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (cgpa.isNotBlank() || credits.isNotBlank()) {
                    TextButton(onClick = { onSave("", "") }) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun GradeScaleDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Grade Scale (10-Point)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AmritaGrade.entries.forEach { grade ->
                    val pts = if (grade.points % 1.0 == 0.0) grade.points.toInt().toString()
                    else String.format(Locale.US, "%.1f", grade.points)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${grade.label} — ${grade.description}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = pts,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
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
                    placeholder = { Text("e.g. 22AIE301") },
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
                    onValueChange = { creditsText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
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

@Composable
private fun M3AumsBengaluruCard(
    state: PortalUiState,
    vm: PortalViewModel
) {
    val snapshot = state.aumsSnapshot
    var expandedSemKey by rememberSaveable { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AUMS Bengaluru",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (snapshot.isEmpty) {
                            "Sync official grades, SGPA & course credits"
                        } else {
                            val cgpaPart = snapshot.currentCgpa?.let { "CGPA $it · " } ?: ""
                            "$cgpaPart${snapshot.semesters.size} semester${if (snapshot.semesters.size == 1) "" else "s"} cached"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!snapshot.isEmpty) {
                        OutlinedButton(
                            onClick = { vm.applyAumsCreditsToGpa() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Apply Credits", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Button(
                        onClick = { vm.syncAumsBengaluru() },
                        enabled = !state.isSyncing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (snapshot.isEmpty) "Sync AUMS" else "Resync",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (!state.aumsStatusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.dismissAumsStatus() }
                ) {
                    Text(
                        text = state.aumsStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            if (snapshot.isEmpty) {
                Text(
                    text = "Sign in to aumsblr.amrita.edu and open Registration, Grades, or Marks. All semesters are read sequentially and saved offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                snapshot.sortedSemesters.forEachIndexed { idx, sem ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    M3AumsSemesterSection(
                        sem = sem,
                        expanded = expandedSemKey == sem.semLabel,
                        onToggle = { expandedSemKey = if (expandedSemKey == sem.semLabel) null else sem.semLabel }
                    )
                }
            }
        }
    }
}

@Composable
private fun M3AumsSemesterSection(
    sem: AumsSemesterRecord,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Semester ${sem.semLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                val meta = buildList {
                    if (!sem.sgpa.isNullOrBlank()) add("SGPA ${sem.sgpa}")
                    if (sem.computedTotalCredits > 0.0) add("${formatCredits(sem.computedTotalCredits)} cr")
                    if (sem.grades.isNotEmpty()) add("${sem.grades.size} grades")
                    else if (sem.registration.isNotEmpty()) add("${sem.registration.size} courses")
                    if (sem.exams.isNotEmpty()) add("${sem.exams.size} exams")
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (expanded) {
            if (sem.grades.isNotEmpty()) {
                val creditsByCode = sem.registration.associate { it.code to it.credits }
                sem.grades.forEach { g ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = CourseCatalog.resolveTitle(g.code, g.name),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val cr = creditsByCode[g.code]
                            Text(
                                text = if (!cr.isNullOrBlank()) "${g.code} · $cr cr" else g.code,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = g.grade.ifBlank { "—" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (sem.registration.isNotEmpty()) {
                sem.registration.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = CourseCatalog.resolveTitle(r.code, r.name),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = r.code,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (r.credits.isNotBlank()) "${r.credits} cr" else "—",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetCgpaSolverDialog(
    baseCgpa: Double,
    baseCredits: Double,
    defaultNextSemCredits: String,
    onDismiss: () -> Unit
) {
    var targetText by remember { mutableStateOf("8.5") }
    var nextCrText by remember { mutableStateOf(defaultNextSemCredits) }
    var remSemsText by remember { mutableStateOf("2") }

    val plan = computeTargetCgpaPlan(
        currentCgpa = baseCgpa,
        completedCredits = baseCredits,
        targetCgpa = targetText.toDoubleOrNull() ?: Double.NaN,
        nextSemCredits = nextCrText.toDoubleOrNull() ?: Double.NaN,
        remainingSemesters = remSemsText.toIntOrNull() ?: 1
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Target CGPA Solver") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current base: ${String.format(Locale.US, "%.2f", baseCgpa)} CGPA over ${formatCredits(baseCredits)} credits",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                    label = { Text("Target CGPA (0–10)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nextCrText,
                    onValueChange = { nextCrText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                    label = { Text("Credits per Upcoming Semester") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = remSemsText,
                    onValueChange = { remSemsText = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Remaining Semesters") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (plan != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val nextText = when {
                                plan.requiredNextSemSgpa <= 0.0 -> "Already achieved!"
                                plan.reachableNextSem -> "Next semester SGPA needed: ${String.format(Locale.US, "%.2f", plan.requiredNextSemSgpa)}"
                                else -> "Next semester: ${String.format(Locale.US, "%.2f", plan.requiredNextSemSgpa)} (exceeds 10.0)"
                            }
                            Text(
                                text = nextText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (plan.reachableNextSem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            if (plan.remainingSemesters > 1) {
                                val avgText = when {
                                    plan.requiredAvgRemainingSgpa <= 0.0 -> "Already achieved across ${plan.remainingSemesters} semesters"
                                    plan.reachableAcrossRemaining -> "Average over ${plan.remainingSemesters} semesters: ${String.format(Locale.US, "%.2f", plan.requiredAvgRemainingSgpa)} SGPA"
                                    else -> "Over ${plan.remainingSemesters} semesters: ${String.format(Locale.US, "%.2f", plan.requiredAvgRemainingSgpa)} (not reachable)"
                                }
                                Text(
                                    text = avgText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (plan.reachableAcrossRemaining) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
