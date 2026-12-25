package edu.amrita.allinone.ui.precision

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.amrita.allinone.data.CourseCatalog
import edu.amrita.allinone.model.AmritaGrade
import edu.amrita.allinone.model.AumsSemesterRecord
import edu.amrita.allinone.model.GpaCourseEntry
import edu.amrita.allinone.model.buildGpaEntriesForTerm
import edu.amrita.allinone.model.computeGpaSummary
import edu.amrita.allinone.model.computeTargetCgpaPlan
import edu.amrita.allinone.model.formatCredits
import edu.amrita.allinone.ui.PortalUiState
import edu.amrita.allinone.ui.PortalViewModel
import edu.amrita.allinone.ui.theme.PrecisionDottedDivider
import edu.amrita.allinone.ui.theme.PrecisionRadii
import edu.amrita.allinone.ui.theme.PrecisionTheme
import edu.amrita.allinone.ui.theme.PrecisionType
import edu.amrita.allinone.ui.theme.dotMatrixBackground
import java.util.Locale

@Composable
fun PrecisionGpaScreen(
    state: PortalUiState,
    vm: PortalViewModel,
    modifier: Modifier = Modifier
) {
    val p = PrecisionTheme.colors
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
    var showPrevCgpaDialog by rememberSaveable { mutableStateOf(false) }
    var showScaleDialog by rememberSaveable { mutableStateOf(false) }
    var showTargetCgpaDialog by rememberSaveable { mutableStateOf(false) }

    if (showAddCourseDialog) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var credits by remember { mutableStateOf("3") }
        AlertDialog(
            onDismissRequest = { showAddCourseDialog = false },
            title = { Text("Add Course") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Course Code (e.g. 21CSE312)") }, singleLine = true)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Course Name") }, singleLine = true)
                    OutlinedTextField(
                        value = credits,
                        onValueChange = { credits = it },
                        label = { Text("Credits") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cr = credits.toDoubleOrNull()?.coerceIn(0.5, 10.0) ?: 3.0
                    if (code.isNotBlank() || name.isNotBlank()) {
                        vm.addCustomGpaCourse(activeTermId, code.trim(), name.trim(), cr)
                        showAddCourseDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddCourseDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPrevCgpaDialog) {
        var cgpaText by remember { mutableStateOf(state.gpaPreviousCgpa) }
        var creditsText by remember { mutableStateOf(state.gpaPreviousCredits) }
        AlertDialog(
            onDismissRequest = { showPrevCgpaDialog = false },
            title = { Text("Previous CGPA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cgpaText,
                        onValueChange = { cgpaText = it },
                        label = { Text("Previous CGPA (e.g. 8.65)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = creditsText,
                        onValueChange = { creditsText = it },
                        label = { Text("Completed Credits (e.g. 110)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setGpaPreviousCgpa(cgpaText.trim())
                    vm.setGpaPreviousCredits(creditsText.trim())
                    showPrevCgpaDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPrevCgpaDialog = false }) { Text("Cancel") } }
        )
    }

    if (showTargetCgpaDialog) {
        var targetText by remember { mutableStateOf("8.5") }
        var nextCrText by remember {
            val guess = if (summary.semesterCredits > 0.0) formatCredits(summary.semesterCredits) else "22"
            mutableStateOf(guess)
        }
        var remSemsText by remember { mutableStateOf("2") }

        val baseCgpa = state.gpaPreviousCgpa.toDoubleOrNull() ?: summary.cgpa
        val baseCreds = state.gpaPreviousCredits.toDoubleOrNull() ?: summary.cumulativeCredits
        val plan = computeTargetCgpaPlan(
            currentCgpa = baseCgpa,
            completedCredits = baseCreds,
            targetCgpa = targetText.toDoubleOrNull() ?: Double.NaN,
            nextSemCredits = nextCrText.toDoubleOrNull() ?: Double.NaN,
            remainingSemesters = remSemsText.toIntOrNull() ?: 1
        )

        AlertDialog(
            onDismissRequest = { showTargetCgpaDialog = false },
            title = { Text("Target CGPA Solver") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Base: ${String.format(Locale.US, "%.2f", baseCgpa)} CGPA over ${formatCredits(baseCreds)} cr",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        label = { Text("Target CGPA (0–10)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = nextCrText,
                        onValueChange = { nextCrText = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                        label = { Text("Credits per Upcoming Semester") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = remSemsText,
                        onValueChange = { remSemsText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Remaining Semesters") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    if (plan != null) {
                        val nextMsg = when {
                            plan.requiredNextSemSgpa <= 0.0 -> "Already achieved!"
                            plan.reachableNextSem -> "Next sem SGPA needed: ${String.format(Locale.US, "%.2f", plan.requiredNextSemSgpa)}"
                            else -> "Next sem: ${String.format(Locale.US, "%.2f", plan.requiredNextSemSgpa)} (exceeds 10.0)"
                        }
                        val avgMsg = when {
                            plan.requiredAvgRemainingSgpa <= 0.0 -> "Already achieved across ${plan.remainingSemesters} sems"
                            plan.reachableAcrossRemaining -> "Avg over ${plan.remainingSemesters} sems: ${String.format(Locale.US, "%.2f", plan.requiredAvgRemainingSgpa)} SGPA"
                            else -> "Avg over ${plan.remainingSemesters} sems: ${String.format(Locale.US, "%.2f", plan.requiredAvgRemainingSgpa)} (unreachable)"
                        }
                        Text(nextMsg, style = PrecisionType.BodySm, color = if (plan.reachableNextSem) p.primary else p.error)
                        if (plan.remainingSemesters > 1) {
                            Text(avgMsg, style = PrecisionType.BodySm, color = if (plan.reachableAcrossRemaining) p.onSurface else p.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTargetCgpaDialog = false }) { Text("Close") } }
        )
    }

    if (showScaleDialog) {
        AlertDialog(
            onDismissRequest = { showScaleDialog = false },
            title = { Text("Amrita 10-Point Grade Scale") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AmritaGrade.entries.forEach { g ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${g.label} — ${g.description}", style = PrecisionType.BodySm)
                            Text(String.format(Locale.US, "%.1f", g.points), style = PrecisionType.MonoSm)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showScaleDialog = false }) { Text("Close") } }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(p.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dot-Matrix 2-Column Split Readout Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceContainer)
                    .dotMatrixBackground(p.dotColor)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(p.primary))
                        Text("LIVE SGPA", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                    }
                    Text(
                        text = String.format(Locale.US, "%.2f", summary.sgpa),
                        style = PrecisionType.DotHero,
                        color = p.onSurface
                    )
                    Text(
                        text = "${formatCredits(summary.semesterCredits)} Credits",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                }

                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(p.outlineStrong))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showPrevCgpaDialog = true }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("PROJ. CGPA", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                    Text(
                        text = String.format(Locale.US, "%.2f", summary.cgpa),
                        style = PrecisionType.DotHero,
                        color = p.onSurface
                    )
                    Text(
                        text = "${formatCredits(summary.cumulativeCredits)} Total Cr",
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                }
            }
        }

        // Controls Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "COURSE GRADE MATRIX (%02d)", entries.size),
                    style = PrecisionType.MonoXs,
                    color = p.onSurfaceMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, if (summary.usesPreviousInputs) p.primary else p.outline, PrecisionRadii.Control)
                            .clickable { showPrevCgpaDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (summary.usesPreviousInputs) "PREV ✓" else "PREV CGPA",
                            style = PrecisionType.MonoXs,
                            color = if (summary.usesPreviousInputs) p.primary else p.onSurfaceMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .clickable { showTargetCgpaDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("TARGET", style = PrecisionType.MonoXs, color = p.primary)
                    }
                    Box(
                        modifier = Modifier
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .clickable { showScaleDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("SCALE", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                    }
                    if (termGrades.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(PrecisionRadii.Control)
                                .background(p.surfaceContainer)
                                .border(1.dp, p.outline, PrecisionRadii.Control)
                                .clickable { vm.clearGpaGradesForTerm(activeTermId) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("RESET", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                        }
                    }
                }
            }
        }

        // Course Grade Table
        if (entries.isEmpty()) {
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
                        text = "SYNC ATTENDANCE OR ADD COURSES BELOW",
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
                    entries.forEachIndexed { idx, entry ->
                        if (idx > 0) PrecisionDottedDivider()
                        PrecisionGpaRow(
                            entry = entry,
                            onCreditsChange = { nextCr -> vm.setGpaCourseCredits(entry.courseKey, nextCr) },
                            onGradeChange = { grade -> vm.setGpaCourseGrade(activeTermId, entry.courseKey, grade) },
                            onDeleteCustom = if (entry.isCustom) {
                                { vm.removeCustomGpaCourse(activeTermId, entry.courseKey) }
                            } else null
                        )
                    }
                }
            }
        }

        // Full-Width Hairline "+ ADD COURSE" Row
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Control)
                    .background(p.surfaceContainer)
                    .border(BorderStroke(1.dp, p.outlineStrong), PrecisionRadii.Control)
                    .clickable { showAddCourseDialog = true }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+ ADD COURSE", style = PrecisionType.MonoXs, color = p.onSurface)
            }
        }

        // AUMS Bengaluru (aumsblr.amrita.edu) Sync & Records Section
        item {
            PrecisionAumsSection(
                state = state,
                vm = vm
            )
        }
    }
}

@Composable
private fun PrecisionAumsSection(
    state: PortalUiState,
    vm: PortalViewModel
) {
    val p = PrecisionTheme.colors
    val snapshot = state.aumsSnapshot
    var expandedSemKey by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AUMS BENGALURU · RECORDS",
                style = PrecisionType.MonoXs,
                color = p.onSurfaceMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!snapshot.isEmpty) {
                    Box(
                        modifier = Modifier
                            .clip(PrecisionRadii.Control)
                            .background(p.surfaceContainer)
                            .border(1.dp, p.outline, PrecisionRadii.Control)
                            .clickable { vm.applyAumsCreditsToGpa() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("APPLY CREDITS", style = PrecisionType.MonoXs, color = p.onSurface)
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(PrecisionRadii.Control)
                        .background(p.surfaceContainer)
                        .border(1.dp, p.primary, PrecisionRadii.Control)
                        .clickable(enabled = !state.isSyncing) { vm.syncAumsBengaluru() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (snapshot.isEmpty) "SYNC AUMS" else "RESYNC",
                        style = PrecisionType.MonoXs,
                        color = p.primary
                    )
                }
            }
        }

        if (!state.aumsStatusMessage.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Control)
                    .background(p.surfaceContainer)
                    .border(1.dp, p.outline, PrecisionRadii.Control)
                    .clickable { vm.dismissAumsStatus() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.aumsStatusMessage,
                    style = PrecisionType.BodySm,
                    color = p.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text("×", style = PrecisionType.MonoSm, color = p.onSurfaceMuted)
            }
        }

        if (snapshot.isEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceContainer)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "PULL REAL CREDITS & OFFICIAL GRADES",
                    style = PrecisionType.MonoXs,
                    color = p.onSurface
                )
                Text(
                    text = "Sign in to aumsblr.amrita.edu and open Registration, Grades, or Marks. All semesters are read sequentially and cached offline.",
                    style = PrecisionType.BodySm,
                    color = p.onSurfaceMuted
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrecisionRadii.Card)
                    .background(p.surfaceContainer)
                    .border(1.dp, p.outline, PrecisionRadii.Card)
            ) {
                if (!snapshot.currentCgpa.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OFFICIAL AUMS CGPA", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                        Text(snapshot.currentCgpa, style = PrecisionType.MonoSm, color = p.primary)
                    }
                    PrecisionDottedDivider()
                }
                snapshot.sortedSemesters.forEachIndexed { idx, sem ->
                    if (idx > 0) PrecisionDottedDivider()
                    val isExpanded = expandedSemKey == sem.semLabel
                    PrecisionAumsSemesterRow(
                        sem = sem,
                        expanded = isExpanded,
                        onToggle = { expandedSemKey = if (isExpanded) null else sem.semLabel }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrecisionAumsSemesterRow(
    sem: AumsSemesterRecord,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val p = PrecisionTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SEMESTER ${sem.semLabel}",
                    style = PrecisionType.MonoSm,
                    color = p.onSurface
                )
                val meta = buildList {
                    if (!sem.sgpa.isNullOrBlank()) add("SGPA ${sem.sgpa}")
                    if (sem.computedTotalCredits > 0.0) add("${formatCredits(sem.computedTotalCredits)} cr")
                    if (sem.grades.isNotEmpty()) add("${sem.grades.size} grades")
                    else if (sem.registration.isNotEmpty()) add("${sem.registration.size} courses")
                    if (sem.exams.isNotEmpty()) add("${sem.exams.size} exams")
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                }
            }
            Text(
                text = if (expanded) "▴" else "▾",
                style = PrecisionType.MonoSm,
                color = p.onSurfaceMuted
            )
        }

        if (expanded) {
            if (sem.grades.isNotEmpty()) {
                val creditsByCode = sem.registration.associate { it.code to it.credits }
                sem.grades.forEach { g ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = CourseCatalog.resolveTitle(g.code, g.name),
                                style = PrecisionType.BodySm,
                                color = p.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val cr = creditsByCode[g.code]
                            Text(
                                text = if (!cr.isNullOrBlank()) "${g.code} · $cr cr" else g.code,
                                style = PrecisionType.MonoXs,
                                color = p.onSurfaceMuted
                            )
                        }
                        Text(
                            text = g.grade.ifBlank { "—" },
                            style = PrecisionType.MonoSm,
                            color = p.primary
                        )
                    }
                }
            } else if (sem.registration.isNotEmpty()) {
                sem.registration.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = CourseCatalog.resolveTitle(r.code, r.name),
                                style = PrecisionType.BodySm,
                                color = p.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(r.code, style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                        }
                        Text(
                            text = if (r.credits.isNotBlank()) "${r.credits} cr" else "—",
                            style = PrecisionType.MonoXs,
                            color = p.onSurfaceMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionGpaRow(
    entry: GpaCourseEntry,
    onCreditsChange: (Double) -> Unit,
    onGradeChange: (AmritaGrade?) -> Unit,
    onDeleteCustom: (() -> Unit)?
) {
    val p = PrecisionTheme.colors
    var gradeMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (entry.courseCode.isNotBlank()) {
                    Text(
                        text = entry.courseCode.uppercase(Locale.ROOT),
                        style = PrecisionType.MonoXs,
                        color = p.onSurfaceMuted
                    )
                }
                if (onDeleteCustom != null) {
                    Text(
                        text = "[DEL]",
                        style = PrecisionType.MonoXs,
                        color = p.error,
                        modifier = Modifier.clickable(onClick = onDeleteCustom)
                    )
                }
            }
            Text(
                text = entry.courseName.ifBlank { entry.courseCode },
                style = PrecisionType.BodyMd,
                color = p.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Credit stepper
            Row(
                modifier = Modifier
                    .clip(PrecisionRadii.Control)
                    .background(p.surface)
                    .border(1.dp, p.outline, PrecisionRadii.Control),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clickable {
                            val next = (entry.credits - 1.0).coerceAtLeast(1.0)
                            onCreditsChange(next)
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("-", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                }
                Text(
                    text = formatCredits(entry.credits),
                    style = PrecisionType.MonoXs,
                    color = p.onSurface,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                Box(
                    modifier = Modifier
                        .clickable {
                            val next = (entry.credits + 1.0).coerceAtMost(8.0)
                            onCreditsChange(next)
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("+", style = PrecisionType.MonoXs, color = p.onSurfaceMuted)
                }
            }

            // Grade dropdown trigger
            Box {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .clip(PrecisionRadii.Control)
                        .background(if (entry.grade != null) p.surface else p.surfaceRecessed)
                        .border(
                            1.dp,
                            if (entry.grade != null) p.outlineStrong else p.outline,
                            PrecisionRadii.Control
                        )
                        .clickable { gradeMenuOpen = true }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = entry.grade?.label ?: "--",
                        style = PrecisionType.MonoXs,
                        color = if (entry.grade != null) p.onSurface else p.onSurfaceMuted
                    )
                }

                DropdownMenu(
                    expanded = gradeMenuOpen,
                    onDismissRequest = { gradeMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Clear (--)") },
                        onClick = {
                            onGradeChange(null)
                            gradeMenuOpen = false
                        }
                    )
                    AmritaGrade.entries.forEach { g ->
                        DropdownMenuItem(
                            text = { Text("${g.label} (${String.format(Locale.US, "%.1f", g.points)}) · ${g.description}") },
                            onClick = {
                                onGradeChange(g)
                                gradeMenuOpen = false
                            }
                        )
                    }
                }
            }
        }
    }
}
