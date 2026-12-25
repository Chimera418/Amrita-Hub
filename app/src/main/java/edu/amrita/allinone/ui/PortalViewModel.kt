package edu.amrita.allinone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import edu.amrita.allinone.data.AllInOnePrefs
import edu.amrita.allinone.data.CourseCatalog
import edu.amrita.allinone.engine.AmritaPortalEngine
import edu.amrita.allinone.engine.AppUpdateChecker
import edu.amrita.allinone.engine.AppUpdateInfo
import edu.amrita.allinone.engine.GeckoPortalCoordinator
import edu.amrita.allinone.engine.PortalAuthRequiredException
import edu.amrita.allinone.engine.StudentProfile
import edu.amrita.allinone.engine.UpdateCheckOutcome
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AmritaGrade
import edu.amrita.allinone.model.AttendanceCourseDiff
import edu.amrita.allinone.model.AttendanceStatus
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.AumsConfig
import edu.amrita.allinone.model.AumsSnapshot
import edu.amrita.allinone.model.AutoSyncInterval
import edu.amrita.allinone.model.CourseMarksGroup
import edu.amrita.allinone.model.CustomGpaCourse
import edu.amrita.allinone.model.MarksTier
import edu.amrita.allinone.model.RawMarkRow
import edu.amrita.allinone.model.SyncChangeEntry
import edu.amrita.allinone.model.buildCourseMarksGroups
import edu.amrita.allinone.model.computeAttendanceDiffs
import edu.amrita.allinone.model.computeNewMarkDiffs
import edu.amrita.allinone.model.formatMarksNumber
import edu.amrita.allinone.model.mergeAumsRecordsPayload
import edu.amrita.allinone.service.PortalSyncScheduler
import edu.amrita.allinone.ui.theme.AppThemeStyle
import edu.amrita.allinone.ui.theme.ThemeMode
import edu.amrita.allinone.ui.theme.UiStyle
import java.io.File
import java.util.Locale
import java.util.UUID
import edu.amrita.feedbackautomater.data.PrefsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SyncTarget { ATTENDANCE, MARKS, BOTH }

data class PortalUiState(
    val isSyncing: Boolean = false,
    val syncStatus: String = "",
    val errorMessage: String? = null,
    val showLoginDialog: Boolean = false,
    val pendingSyncAfterLogin: SyncTarget? = null,
    val selectedTabIndex: Int = 0,
    val themeStyle: AppThemeStyle = AppThemeStyle.AMRITA_CRIMSON,
    val amoledBlack: Boolean = false,
    val uiStyle: UiStyle = UiStyle.MATERIAL_3,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // Attendance
    val attendanceSubjects: List<AttendanceSubject> = emptyList(),
    val attendanceByTerm: Map<String, List<AttendanceSubject>> = emptyMap(),
    val attendanceTerms: List<AcademicTermOption> = emptyList(),
    val selectedAttendanceTermId: String = "",
    val minAttendancePercent: Int = 75,
    val includeMedical: Boolean = false,
    val attendanceStatusFilter: AttendanceStatus? = null,
    val attendanceSearch: String = "",
    val lastAttendanceSyncMs: Long = 0L,
    // Marks
    val rawMarkRows: List<RawMarkRow> = emptyList(),
    val marksByTerm: Map<String, List<RawMarkRow>> = emptyMap(),
    val courseMarksGroups: List<CourseMarksGroup> = emptyList(),
    val marksTerms: List<AcademicTermOption> = emptyList(),
    val selectedMarksTermId: String = "default",
    val marksTierFilter: MarksTier? = null,
    val marksSearch: String = "",
    val expandedCourseCodes: Set<String> = emptySet(),
    val lastMarksSyncMs: Long = 0L,
    // Optional auto-login credentials (in-memory only for password)
    val savedEmailHint: String = "",
    val studentName: String = "",
    val studentRoll: String = "",
    // GPA Calculator (Amrita Bengaluru)
    val selectedGpaTermId: String = "",
    val gpaCourseCredits: Map<String, Double> = emptyMap(),
    val gpaGradesByTerm: Map<String, Map<String, AmritaGrade>> = emptyMap(),
    val gpaCustomCoursesByTerm: Map<String, List<CustomGpaCourse>> = emptyMap(),
    val gpaPreviousCgpa: String = "",
    val gpaPreviousCredits: String = "",
    // AUMS Bengaluru (aumsblr.amrita.edu)
    val aumsSnapshot: AumsSnapshot = AumsSnapshot(),
    val aumsStatusMessage: String? = null,
    // GitHub Releases Update Checker
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val updateStatusMessage: String? = null,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Float? = null,
    val updateDownloadedBytes: Long = 0L,
    val updateTotalBytes: Long = 0L,
    val downloadedUpdatePath: String? = null,
    val updateDownloadError: String? = null,
    val updateNeedsInstallPermission: Boolean = false,
    // Auto-Sync, Diffs & Changelog
    val autoSyncInterval: AutoSyncInterval = AutoSyncInterval.OFF,
    val autoSyncCollegeHoursOnly: Boolean = true,
    val autoSyncWifiOnly: Boolean = false,
    val notifyShortage: Boolean = false,
    val notifyNewMarks: Boolean = false,
    val notifyAttendanceUpdates: Boolean = false,
    val attendanceDiffsByKey: Map<String, AttendanceCourseDiff> = emptyMap(),
    val newMarkCourseCodes: Set<String> = emptySet(),
    val syncChangelog: List<SyncChangeEntry> = emptyList(),
    // Backup & Restore status
    val backupStatusMessage: String? = null
)

class PortalViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AllInOnePrefs(application.applicationContext)
    private val feedbackPrefs = PrefsManager(application.applicationContext)
    private val engine = AmritaPortalEngine(application.applicationContext)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<PortalUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            CourseCatalog.warmUp(application.applicationContext)
        }
        checkForAppUpdate(silent = true)
        PortalSyncScheduler.reschedule(application.applicationContext, prefs)
        silentRefreshIfStale()
    }

    private fun loadInitialState(): PortalUiState {
        val (fallbackAtt, attTerms) = prefs.loadAttendanceCache()
        val attByTerm = prefs.loadAttendanceByTerm().toMutableMap()
        val savedAttTerm = prefs.lastAttendanceTermId
        if (savedAttTerm.isNotBlank() && !attByTerm.containsKey(savedAttTerm) && fallbackAtt.isNotEmpty()) {
            attByTerm[savedAttTerm] = fallbackAtt
        }
        val activeAttTerm = savedAttTerm.ifBlank {
            attTerms.firstOrNull { it.selected }?.id ?: attTerms.firstOrNull()?.id ?: ""
        }
        val activeAttSubjects = attByTerm[activeAttTerm] ?: fallbackAtt

        val (fallbackMarks, markTerms) = prefs.loadMarksCache()
        val marksByTerm = prefs.loadMarksByTerm().toMutableMap()
        val savedMarksTerm = prefs.lastMarksTermId
        if (savedMarksTerm.isNotBlank() && !marksByTerm.containsKey(savedMarksTerm) && fallbackMarks.isNotEmpty()) {
            marksByTerm[savedMarksTerm] = fallbackMarks
        }
        val activeMarksTerm = savedMarksTerm.ifBlank {
            markTerms.firstOrNull { it.selected }?.id ?: markTerms.firstOrNull()?.id ?: "default"
        }
        val activeMarkRows = marksByTerm[activeMarksTerm] ?: fallbackMarks
        val groups = buildCourseMarksGroups(activeMarkRows, activeMarksTerm) { key -> prefs.getCustomMaxMark(key) }

        val savedAttFilter = prefs.lastAttendanceFilter.let { name ->
            AttendanceStatus.entries.firstOrNull { it.name == name }
        }
        val savedMarksFilter = prefs.lastMarksTierFilter.let { name ->
            MarksTier.entries.firstOrNull { it.name == name }
        }

        val savedAumsSnapshot = prefs.loadAumsSnapshot()
        val loadedGpaCredits = prefs.loadGpaCourseCredits().toMutableMap()
        val loadedGpaGradesByTerm = prefs.loadGpaGradesByTerm().mapValues { it.value.toMutableMap() }.toMutableMap()
        var loadedPrevCgpa = prefs.gpaPreviousCgpa
        var loadedPrevCreds = prefs.gpaPreviousCredits
        val activeGpaTerm = prefs.lastGpaTermId.ifBlank { activeAttTerm }

        // Auto-populate CGPA, credits, and official grades from cached AUMS records if blank
        if (!savedAumsSnapshot.isEmpty) {
            savedAumsSnapshot.extractCourseCredits().forEach { (code, cr) ->
                if (!loadedGpaCredits.containsKey(code)) loadedGpaCredits[code] = cr
            }
            val aumsGrades = savedAumsSnapshot.extractGradesByCourseCode()
            val activeTermCodes = (attByTerm[activeGpaTerm] ?: activeAttSubjects)
                .map { edu.amrita.allinone.model.gpaCourseKey(it.courseCode, it.courseName) }
                .filter { it.isNotBlank() }
                .toSet()
            if (aumsGrades.isNotEmpty() && activeGpaTerm.isNotBlank()) {
                val termMap = loadedGpaGradesByTerm.getOrPut(activeGpaTerm) { linkedMapOf() }
                activeTermCodes.forEach { code ->
                    if (!termMap.containsKey(code)) {
                        aumsGrades[code]?.let { termMap[code] = it }
                    }
                }
            }
            val activeHasGraded = loadedGpaGradesByTerm[activeGpaTerm].orEmpty().isNotEmpty()
            val computed = savedAumsSnapshot.computeCgpaAndCredits(
                excludeCourseCodes = if (activeHasGraded) activeTermCodes else emptySet()
            )
            if (computed != null) {
                if (loadedPrevCgpa.isBlank()) {
                    loadedPrevCgpa = String.format(Locale.US, "%.2f", computed.first)
                }
                if (loadedPrevCreds.isBlank()) {
                    loadedPrevCreds = if (computed.second % 1.0 == 0.0) {
                        computed.second.toInt().toString()
                    } else {
                        String.format(Locale.US, "%.1f", computed.second)
                    }
                }
            }
        }

        return PortalUiState(
            selectedTabIndex = prefs.lastSelectedTab,
            themeStyle = AppThemeStyle.fromKey(prefs.appThemeKey),
            amoledBlack = prefs.amoledBlack,
            uiStyle = UiStyle.fromKey(prefs.uiStyleKey),
            themeMode = ThemeMode.fromKey(prefs.themeModeKey),
            attendanceSubjects = activeAttSubjects,
            attendanceByTerm = attByTerm,
            attendanceTerms = attTerms,
            selectedAttendanceTermId = activeAttTerm,
            minAttendancePercent = prefs.minAttendancePercent,
            includeMedical = prefs.includeMedicalLeave,
            attendanceStatusFilter = savedAttFilter,
            lastAttendanceSyncMs = prefs.lastAttendanceSyncMs,
            rawMarkRows = activeMarkRows,
            marksByTerm = marksByTerm,
            courseMarksGroups = groups,
            marksTerms = markTerms,
            selectedMarksTermId = activeMarksTerm,
            marksTierFilter = savedMarksFilter,
            expandedCourseCodes = prefs.expandedCourseCodes,
            lastMarksSyncMs = prefs.lastMarksSyncMs,
            savedEmailHint = feedbackPrefs.lastEmailOrRoll,
            studentName = prefs.studentName,
            studentRoll = prefs.studentRoll,
            selectedGpaTermId = activeGpaTerm,
            gpaCourseCredits = loadedGpaCredits,
            gpaGradesByTerm = loadedGpaGradesByTerm,
            gpaCustomCoursesByTerm = prefs.loadGpaCustomCoursesByTerm(),
            gpaPreviousCgpa = loadedPrevCgpa,
            gpaPreviousCredits = loadedPrevCreds,
            aumsSnapshot = savedAumsSnapshot,
            autoSyncInterval = AutoSyncInterval.fromKey(prefs.autoSyncIntervalKey),
            autoSyncCollegeHoursOnly = prefs.autoSyncCollegeHoursOnly,
            autoSyncWifiOnly = prefs.autoSyncWifiOnly,
            notifyShortage = prefs.notifyShortage,
            notifyNewMarks = prefs.notifyNewMarks,
            notifyAttendanceUpdates = prefs.notifyAttendanceUpdates,
            syncChangelog = prefs.loadSyncChangelog()
        )
    }

    // ---- Navigation / Global UI State ----

    fun setSelectedTab(index: Int) {
        val clamped = index.coerceIn(0, 3)
        prefs.lastSelectedTab = clamped
        _uiState.update { it.copy(selectedTabIndex = clamped) }
    }

    fun setThemeStyle(style: AppThemeStyle) {
        prefs.appThemeKey = style.storageKey
        _uiState.update { it.copy(themeStyle = style) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        prefs.amoledBlack = enabled
        _uiState.update { it.copy(amoledBlack = enabled) }
    }

    fun setUiStyle(style: UiStyle) {
        prefs.uiStyleKey = style.storageKey
        _uiState.update { it.copy(uiStyle = style) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeModeKey = mode.storageKey
        _uiState.update { it.copy(themeMode = mode) }
    }

    // ---- Auto-Sync, Notifications, Changelog & Backup ----

    fun setAutoSyncInterval(interval: AutoSyncInterval) {
        prefs.autoSyncIntervalKey = interval.storageKey
        PortalSyncScheduler.reschedule(getApplication<Application>().applicationContext, prefs)
        _uiState.update { it.copy(autoSyncInterval = interval) }
    }

    fun setAutoSyncCollegeHoursOnly(enabled: Boolean) {
        prefs.autoSyncCollegeHoursOnly = enabled
        PortalSyncScheduler.reschedule(getApplication<Application>().applicationContext, prefs)
        _uiState.update { it.copy(autoSyncCollegeHoursOnly = enabled) }
    }

    fun setAutoSyncWifiOnly(enabled: Boolean) {
        prefs.autoSyncWifiOnly = enabled
        PortalSyncScheduler.reschedule(getApplication<Application>().applicationContext, prefs)
        _uiState.update { it.copy(autoSyncWifiOnly = enabled) }
    }

    fun setNotifyShortage(enabled: Boolean) {
        prefs.notifyShortage = enabled
        _uiState.update { it.copy(notifyShortage = enabled) }
    }

    fun setNotifyNewMarks(enabled: Boolean) {
        prefs.notifyNewMarks = enabled
        _uiState.update { it.copy(notifyNewMarks = enabled) }
    }

    fun setNotifyAttendanceUpdates(enabled: Boolean) {
        prefs.notifyAttendanceUpdates = enabled
        _uiState.update { it.copy(notifyAttendanceUpdates = enabled) }
    }

    fun clearSyncChangelog() {
        prefs.clearSyncChangelog()
        _uiState.update {
            it.copy(
                syncChangelog = emptyList(),
                attendanceDiffsByKey = emptyMap(),
                newMarkCourseCodes = emptySet()
            )
        }
    }

    fun exportBackupJson(): String = prefs.exportBackupJson()

    fun setBackupStatusMessage(msg: String?) {
        _uiState.update { it.copy(backupStatusMessage = msg) }
    }

    fun importBackupJson(rawJson: String) {
        val result = prefs.importBackupJson(rawJson)
        if (result.isSuccess) {
            PortalSyncScheduler.reschedule(getApplication<Application>().applicationContext, prefs)
            val refreshed = loadInitialState()
            _uiState.update { current ->
                current.copy(
                    minAttendancePercent = refreshed.minAttendancePercent,
                    includeMedical = refreshed.includeMedical,
                    themeStyle = refreshed.themeStyle,
                    amoledBlack = refreshed.amoledBlack,
                    courseMarksGroups = refreshed.courseMarksGroups,
                    gpaCourseCredits = refreshed.gpaCourseCredits,
                    gpaGradesByTerm = refreshed.gpaGradesByTerm,
                    gpaCustomCoursesByTerm = refreshed.gpaCustomCoursesByTerm,
                    gpaPreviousCgpa = refreshed.gpaPreviousCgpa,
                    gpaPreviousCredits = refreshed.gpaPreviousCredits,
                    autoSyncInterval = refreshed.autoSyncInterval,
                    autoSyncCollegeHoursOnly = refreshed.autoSyncCollegeHoursOnly,
                    autoSyncWifiOnly = refreshed.autoSyncWifiOnly,
                    notifyShortage = refreshed.notifyShortage,
                    notifyNewMarks = refreshed.notifyNewMarks,
                    notifyAttendanceUpdates = refreshed.notifyAttendanceUpdates,
                    backupStatusMessage = result.getOrNull()
                )
            }
        } else {
            _uiState.update {
                it.copy(backupStatusMessage = "Import failed: ${result.exceptionOrNull()?.message ?: "Invalid file"}")
            }
        }
    }

    /** Quietly refreshes in the background on app open if already signed in and cache is older than 20 minutes. */
    fun silentRefreshIfStale() {
        val state = _uiState.value
        if (state.isSyncing) return
        val hasSessionData = state.attendanceSubjects.isNotEmpty() || state.rawMarkRows.isNotEmpty() || state.studentRoll.isNotBlank()
        if (!hasSessionData) return
        val lastSync = maxOf(state.lastAttendanceSyncMs, state.lastMarksSyncMs)
        val staleMs = 20L * 60L * 1000L
        if (System.currentTimeMillis() - lastSync < staleMs) return

        viewModelScope.launch {
            val pair = engine.tryFetchBothSilent(
                attendanceTermId = _uiState.value.selectedAttendanceTermId.ifBlank { null },
                marksTermId = _uiState.value.selectedMarksTermId.takeIf { it != "default" }
            ) ?: return@launch

            val (att, marks) = pair
            val now = System.currentTimeMillis()
            saveStudent(
                StudentProfile(
                    name = att.student.name.ifBlank { marks.student.name },
                    roll = att.student.roll.ifBlank { marks.student.roll }
                )
            )
            val prevAtt = _uiState.value.attendanceByTerm[att.activeTermId] ?: _uiState.value.attendanceSubjects
            val prevMarks = _uiState.value.marksByTerm[marks.activeTermId] ?: _uiState.value.rawMarkRows
            val (attDiffMap, newMarkCodes, updatedChangelog) = recordSyncDiffs(
                prevAtt = prevAtt,
                newAtt = att.subjects,
                prevMarks = prevMarks,
                newMarks = marks.rows,
                nowMs = now
            )

            val mergedAttByTerm = _uiState.value.attendanceByTerm.toMutableMap().apply {
                putAll(att.byTerm)
                if (att.activeTermId.isNotBlank()) put(att.activeTermId, att.subjects)
            }
            val mergedMarksByTerm = _uiState.value.marksByTerm.toMutableMap().apply {
                putAll(marks.byTerm)
                if (marks.activeTermId.isNotBlank()) put(marks.activeTermId, marks.rows)
            }

            withContext(Dispatchers.IO) {
                prefs.saveAttendanceCache(att.subjects, att.terms, mergedAttByTerm)
                prefs.lastAttendanceSyncMs = now
                if (att.activeTermId.isNotBlank()) prefs.lastAttendanceTermId = att.activeTermId
                prefs.saveMarksCache(marks.rows, marks.terms, mergedMarksByTerm)
                prefs.lastMarksSyncMs = now
                if (marks.activeTermId.isNotBlank()) prefs.lastMarksTermId = marks.activeTermId
            }

            val groups = buildCourseMarksGroups(marks.rows, marks.activeTermId) { key ->
                prefs.getCustomMaxMark(key)
            }

            _uiState.update {
                it.copy(
                    attendanceSubjects = att.subjects,
                    attendanceByTerm = mergedAttByTerm,
                    attendanceTerms = att.terms,
                    selectedAttendanceTermId = att.activeTermId.ifBlank { it.selectedAttendanceTermId },
                    lastAttendanceSyncMs = now,
                    rawMarkRows = marks.rows,
                    marksByTerm = mergedMarksByTerm,
                    courseMarksGroups = groups,
                    marksTerms = marks.terms,
                    selectedMarksTermId = marks.activeTermId,
                    lastMarksSyncMs = now,
                    attendanceDiffsByKey = if (attDiffMap.isNotEmpty()) attDiffMap else it.attendanceDiffsByKey,
                    newMarkCourseCodes = if (newMarkCodes.isNotEmpty()) newMarkCodes else it.newMarkCourseCodes,
                    syncChangelog = updatedChangelog
                )
            }
        }
    }

    private fun recordSyncDiffs(
        prevAtt: List<AttendanceSubject>,
        newAtt: List<AttendanceSubject>,
        prevMarks: List<RawMarkRow>,
        newMarks: List<RawMarkRow>,
        nowMs: Long
    ): Triple<Map<String, AttendanceCourseDiff>, Set<String>, List<SyncChangeEntry>> {
        val state = _uiState.value
        val attDiffs = computeAttendanceDiffs(prevAtt, newAtt, state.minAttendancePercent, state.includeMedical)
        val markDiffs = computeNewMarkDiffs(prevMarks, newMarks)
        val entries = mutableListOf<SyncChangeEntry>()

        attDiffs.forEach { d ->
            val pct = String.format(Locale.US, "%.1f%%", d.newPercent)
            entries += SyncChangeEntry(
                timestampMs = nowMs,
                category = if (d.droppedBelowTarget) "shortage" else "attendance",
                title = d.courseCode.ifBlank { d.courseName },
                detail = "${d.summaryBadge} ($pct)"
            )
        }
        markDiffs.forEach { m ->
            entries += SyncChangeEntry(
                timestampMs = nowMs,
                category = "marks",
                title = m.courseCode.ifBlank { m.courseName },
                detail = "${m.label}: ${formatMarksNumber(m.obtained)}/${formatMarksNumber(m.maxMarks)}"
            )
        }

        val updatedLog = if (entries.isNotEmpty()) prefs.appendSyncChangelog(entries) else prefs.loadSyncChangelog()
        val diffMap = attDiffs.associateBy { it.courseKey }
        val markCodes = markDiffs.map { it.courseCode.trim().uppercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        return Triple(diffMap, markCodes, updatedLog)
    }

    // ---- GPA Calculator controls ----

    fun selectGpaTerm(termId: String) {
        prefs.lastGpaTermId = termId
        _uiState.update { it.copy(selectedGpaTermId = termId) }
    }

    fun setGpaCourseCredits(courseKey: String, credits: Double) {
        if (!credits.isFinite() || credits < 0.0 || credits > 12.0) return
        val next = _uiState.value.gpaCourseCredits.toMutableMap().apply { put(courseKey, credits) }
        prefs.saveGpaCourseCredits(next)
        _uiState.update { it.copy(gpaCourseCredits = next) }
    }

    fun setGpaCourseGrade(termId: String, courseKey: String, grade: AmritaGrade?) {
        val allTerms = _uiState.value.gpaGradesByTerm.toMutableMap()
        val termMap = allTerms[termId]?.toMutableMap() ?: linkedMapOf()
        if (grade == null) {
            termMap.remove(courseKey)
        } else {
            termMap[courseKey] = grade
        }
        if (termMap.isEmpty()) {
            allTerms.remove(termId)
        } else {
            allTerms[termId] = termMap
        }
        prefs.saveGpaGradesByTerm(allTerms)
        _uiState.update { it.copy(gpaGradesByTerm = allTerms) }
    }

    fun clearGpaGradesForTerm(termId: String) {
        val allTerms = _uiState.value.gpaGradesByTerm.toMutableMap().apply { remove(termId) }
        prefs.saveGpaGradesByTerm(allTerms)
        _uiState.update { it.copy(gpaGradesByTerm = allTerms) }
    }

    fun addCustomGpaCourse(termId: String, courseCode: String, courseName: String, credits: Double) {
        val cleanCode = courseCode.trim()
        val cleanName = courseName.trim()
        if (cleanCode.isEmpty() && cleanName.isEmpty()) return
        val safeCredits = credits.takeIf { it.isFinite() && it in 0.0..12.0 } ?: 3.0
        val id = "custom_${UUID.randomUUID()}"
        val entry = CustomGpaCourse(
            id = id,
            termId = termId,
            courseCode = cleanCode,
            courseName = cleanName.ifBlank { cleanCode },
            credits = safeCredits
        )
        val nextCustom = _uiState.value.gpaCustomCoursesByTerm.toMutableMap()
        nextCustom[termId] = nextCustom[termId].orEmpty() + entry
        val nextCredits = _uiState.value.gpaCourseCredits.toMutableMap().apply { put(id, safeCredits) }
        prefs.saveGpaCustomCoursesByTerm(nextCustom)
        prefs.saveGpaCourseCredits(nextCredits)
        _uiState.update { it.copy(gpaCustomCoursesByTerm = nextCustom, gpaCourseCredits = nextCredits) }
    }

    fun removeCustomGpaCourse(termId: String, courseId: String) {
        val nextCustom = _uiState.value.gpaCustomCoursesByTerm.toMutableMap()
        val filtered = nextCustom[termId].orEmpty().filterNot { it.id == courseId }
        if (filtered.isEmpty()) nextCustom.remove(termId) else nextCustom[termId] = filtered

        val nextGrades = _uiState.value.gpaGradesByTerm.toMutableMap()
        nextGrades[termId]?.toMutableMap()?.let { m ->
            m.remove(courseId)
            if (m.isEmpty()) nextGrades.remove(termId) else nextGrades[termId] = m
        }

        val nextCredits = _uiState.value.gpaCourseCredits.toMutableMap().apply { remove(courseId) }
        prefs.saveGpaCustomCoursesByTerm(nextCustom)
        prefs.saveGpaGradesByTerm(nextGrades)
        prefs.saveGpaCourseCredits(nextCredits)
        _uiState.update {
            it.copy(
                gpaCustomCoursesByTerm = nextCustom,
                gpaGradesByTerm = nextGrades,
                gpaCourseCredits = nextCredits
            )
        }
    }

    fun setGpaPreviousCgpa(raw: String) {
        val clean = raw.filter { it.isDigit() || it == '.' }.take(6)
        prefs.gpaPreviousCgpa = clean
        _uiState.update { it.copy(gpaPreviousCgpa = clean) }
    }

    fun setGpaPreviousCredits(raw: String) {
        val clean = raw.filter { it.isDigit() || it == '.' }.take(6)
        prefs.gpaPreviousCredits = clean
        _uiState.update { it.copy(gpaPreviousCredits = clean) }
    }

    // ---- In-App GitHub Update Checker ----

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusMessage = if (silent) it.updateStatusMessage else "Checking GitHub releases…"
                )
            }
            when (val outcome = AppUpdateChecker.checkForUpdate()) {
                is UpdateCheckOutcome.Available -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = outcome.info,
                            updateStatusMessage = "Update v${outcome.info.latestVersion} available"
                        )
                    }
                }
                is UpdateCheckOutcome.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            updateStatusMessage = if (silent) null else "You're up to date (v${outcome.currentVersion})"
                        )
                    }
                }
                is UpdateCheckOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = if (silent) null else "Update check failed: ${outcome.message}"
                        )
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val state = _uiState.value
        val update = state.availableUpdate ?: return
        if (state.isDownloadingUpdate || !update.isDirectApk) return

        val appContext = getApplication<Application>().applicationContext
        val existingPath = state.downloadedUpdatePath
        if (!existingPath.isNullOrBlank()) {
            val existingFile = File(existingPath)
            if (existingFile.exists() && existingFile.length() > 0L) {
                triggerApkInstall(appContext, existingFile)
                return
            }
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadProgress = null,
                    updateDownloadedBytes = 0L,
                    updateTotalBytes = update.assetSizeBytes,
                    updateDownloadError = null,
                    updateNeedsInstallPermission = false
                )
            }
            try {
                val apkFile = AppUpdateChecker.downloadApk(
                    context = appContext,
                    update = update,
                    onProgress = { downloaded, total ->
                        val frac = if (total > 0L) {
                            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else null
                        _uiState.update {
                            it.copy(
                                updateDownloadProgress = frac,
                                updateDownloadedBytes = downloaded,
                                updateTotalBytes = total
                            )
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = 1f,
                        downloadedUpdatePath = apkFile.absolutePath,
                        updateDownloadError = null
                    )
                }
                triggerApkInstall(appContext, apkFile)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = null,
                        updateDownloadError = e.message?.take(100) ?: "Download failed."
                    )
                }
            }
        }
    }

    private fun triggerApkInstall(context: android.content.Context, apkFile: File) {
        if (!AppUpdateChecker.canRequestPackageInstalls(context)) {
            _uiState.update {
                it.copy(
                    updateNeedsInstallPermission = true,
                    updateDownloadError = null
                )
            }
            runCatching { AppUpdateChecker.openUnknownSourcesSettings(context) }
            return
        }
        _uiState.update { it.copy(updateNeedsInstallPermission = false, updateDownloadError = null) }
        try {
            AppUpdateChecker.launchApkInstaller(context, apkFile)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(updateDownloadError = e.message?.take(100) ?: "Could not launch installer.")
            }
        }
    }

    // ---- Attendance controls ----

    fun setMinAttendancePercent(percent: Int) {
        val clamped = percent.coerceIn(50, 99)
        prefs.minAttendancePercent = clamped
        _uiState.update { it.copy(minAttendancePercent = clamped) }
    }

    fun setIncludeMedical(include: Boolean) {
        prefs.includeMedicalLeave = include
        _uiState.update { it.copy(includeMedical = include) }
    }

    fun setAttendanceStatusFilter(status: AttendanceStatus?) {
        prefs.lastAttendanceFilter = status?.name.orEmpty()
        _uiState.update { it.copy(attendanceStatusFilter = status) }
    }

    fun setAttendanceSearch(query: String) {
        _uiState.update { it.copy(attendanceSearch = query) }
    }

    /** Instant 0ms local semester switch using cached all-semester data; falls back to web sync only if uncached. */
    fun selectAttendanceTerm(termId: String) {
        val state = _uiState.value
        prefs.lastAttendanceTermId = termId
        val cached = state.attendanceByTerm[termId]
        if (cached != null) {
            _uiState.update {
                it.copy(
                    selectedAttendanceTermId = termId,
                    attendanceSubjects = cached,
                    errorMessage = if (cached.isEmpty()) "No attendance records found for this term." else null
                )
            }
        } else {
            refreshAttendance(termId = termId)
        }
    }

    // ---- Marks controls ----

    fun setMarksTierFilter(tier: MarksTier?) {
        prefs.lastMarksTierFilter = tier?.name.orEmpty()
        _uiState.update { it.copy(marksTierFilter = tier) }
    }

    fun setMarksSearch(query: String) {
        _uiState.update { it.copy(marksSearch = query) }
    }

    /** Instant 0ms local semester switch for marks using cached all-semester data; falls back to web sync if uncached. */
    fun selectMarksTerm(termId: String) {
        val state = _uiState.value
        prefs.lastMarksTermId = termId
        val cached = state.marksByTerm[termId]
        if (cached != null) {
            val groups = buildCourseMarksGroups(cached, termId) { key -> prefs.getCustomMaxMark(key) }
            _uiState.update {
                it.copy(
                    selectedMarksTermId = termId,
                    rawMarkRows = cached,
                    courseMarksGroups = groups,
                    errorMessage = if (cached.isEmpty()) "No marks found for this term." else null
                )
            }
        } else {
            refreshMarks(termId = termId)
        }
    }

    fun toggleCourseExpanded(courseCode: String) {
        _uiState.update { state ->
            val next = if (courseCode in state.expandedCourseCodes) {
                state.expandedCourseCodes - courseCode
            } else {
                state.expandedCourseCodes + courseCode
            }
            prefs.expandedCourseCodes = next
            state.copy(expandedCourseCodes = next)
        }
    }

    fun updateAssessmentTargetMax(storageKey: String, newMax: Double) {
        if (!newMax.isFinite() || newMax <= 0.0) return
        prefs.setCustomMaxMark(storageKey, newMax)
        rebuildMarksGroups()
    }

    fun resetCourseMaxMarks(courseCode: String) {
        val group = _uiState.value.courseMarksGroups.firstOrNull { it.courseCode == courseCode } ?: return
        group.assessments.forEach { prefs.removeCustomMaxMark(it.storageKey) }
        rebuildMarksGroups()
    }

    fun resetAllMaxMarks() {
        prefs.clearAllCustomMaxMarks()
        rebuildMarksGroups()
    }

    private fun rebuildMarksGroups() {
        _uiState.update { state ->
            val rebuilt = buildCourseMarksGroups(
                rows = state.rawMarkRows,
                academicTerm = state.selectedMarksTermId
            ) { key -> prefs.getCustomMaxMark(key) }
            state.copy(courseMarksGroups = rebuilt)
        }
    }

    // ---- Auth & Sync ----

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun openInteractiveLogin(afterLogin: SyncTarget? = SyncTarget.BOTH) {
        _uiState.update {
            it.copy(
                showLoginDialog = true,
                pendingSyncAfterLogin = afterLogin,
                errorMessage = null
            )
        }
    }

    fun closeInteractiveLogin() {
        _uiState.update { it.copy(showLoginDialog = false) }
    }

    fun onInteractiveLoginSuccess() {
        val next = _uiState.value.pendingSyncAfterLogin
        _uiState.update { it.copy(showLoginDialog = false, pendingSyncAfterLogin = null) }
        when (next) {
            SyncTarget.ATTENDANCE -> refreshAttendance()
            SyncTarget.MARKS -> refreshMarks()
            SyncTarget.BOTH -> refreshBoth()
            null -> Unit
        }
    }

    fun refreshAttendance(termId: String? = null, email: String? = null, password: String? = null) {
        if (_uiState.value.isSyncing) return
        val targetTerm = termId ?: _uiState.value.selectedAttendanceTermId.ifBlank { null }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncStatus = "Syncing all semesters...", errorMessage = null) }
            try {
                val result = engine.fetchAttendance(
                    termId = targetTerm,
                    email = email,
                    password = password,
                    onStatus = { msg -> _uiState.update { it.copy(syncStatus = msg) } }
                )
                saveStudent(result.student)
                val now = System.currentTimeMillis()
                val mergedByTerm = _uiState.value.attendanceByTerm.toMutableMap().apply {
                    putAll(result.byTerm)
                    if (result.activeTermId.isNotBlank()) put(result.activeTermId, result.subjects)
                }
                val activeId = targetTerm?.takeIf { mergedByTerm.containsKey(it) } ?: result.activeTermId
                val activeSubjects = mergedByTerm[activeId] ?: result.subjects
                val prevSubjects = _uiState.value.attendanceByTerm[activeId] ?: _uiState.value.attendanceSubjects
                val (attDiffMap, _, updatedChangelog) = recordSyncDiffs(
                    prevAtt = prevSubjects,
                    newAtt = activeSubjects,
                    prevMarks = emptyList(),
                    newMarks = emptyList(),
                    nowMs = now
                )

                withContext(Dispatchers.IO) {
                    prefs.saveAttendanceCache(activeSubjects, result.terms, mergedByTerm)
                    prefs.lastAttendanceSyncMs = now
                    prefs.lastAttendanceTermId = activeId
                }

                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        attendanceSubjects = activeSubjects,
                        attendanceByTerm = mergedByTerm,
                        attendanceTerms = result.terms,
                        selectedAttendanceTermId = activeId,
                        lastAttendanceSyncMs = now,
                        attendanceDiffsByKey = attDiffMap,
                        syncChangelog = updatedChangelog,
                        errorMessage = if (activeSubjects.isEmpty()) "No attendance records found for this term." else null
                    )
                }
            } catch (_: PortalAuthRequiredException) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        showLoginDialog = true,
                        pendingSyncAfterLogin = SyncTarget.ATTENDANCE
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        errorMessage = e.message ?: "Failed to fetch attendance."
                    )
                }
            }
        }
    }

    fun refreshMarks(termId: String? = null, email: String? = null, password: String? = null) {
        if (_uiState.value.isSyncing) return
        val targetTerm = termId ?: _uiState.value.selectedMarksTermId.takeIf { it != "default" }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncStatus = "Syncing all marks...", errorMessage = null) }
            try {
                val result = engine.fetchMarks(
                    termId = targetTerm,
                    email = email,
                    password = password,
                    onStatus = { msg -> _uiState.update { it.copy(syncStatus = msg) } }
                )
                saveStudent(result.student)
                val now = System.currentTimeMillis()
                val mergedByTerm = _uiState.value.marksByTerm.toMutableMap().apply {
                    putAll(result.byTerm)
                    if (result.activeTermId.isNotBlank()) put(result.activeTermId, result.rows)
                }
                val activeId = targetTerm?.takeIf { mergedByTerm.containsKey(it) } ?: result.activeTermId
                val activeRows = mergedByTerm[activeId] ?: result.rows
                val prevRows = _uiState.value.marksByTerm[activeId] ?: _uiState.value.rawMarkRows
                val (_, newMarkCodes, updatedChangelog) = recordSyncDiffs(
                    prevAtt = emptyList(),
                    newAtt = emptyList(),
                    prevMarks = prevRows,
                    newMarks = activeRows,
                    nowMs = now
                )

                withContext(Dispatchers.IO) {
                    prefs.saveMarksCache(activeRows, result.terms, mergedByTerm)
                    prefs.lastMarksSyncMs = now
                    prefs.lastMarksTermId = activeId
                }

                val groups = buildCourseMarksGroups(activeRows, activeId) { key ->
                    prefs.getCustomMaxMark(key)
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        rawMarkRows = activeRows,
                        marksByTerm = mergedByTerm,
                        courseMarksGroups = groups,
                        marksTerms = result.terms,
                        selectedMarksTermId = activeId,
                        lastMarksSyncMs = now,
                        newMarkCourseCodes = newMarkCodes,
                        syncChangelog = updatedChangelog,
                        errorMessage = if (activeRows.isEmpty()) "No marks found for this term." else null
                    )
                }
            } catch (_: PortalAuthRequiredException) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        showLoginDialog = true,
                        pendingSyncAfterLogin = SyncTarget.MARKS
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        errorMessage = e.message ?: "Failed to fetch marks."
                    )
                }
            }
        }
    }

    fun refreshBoth(email: String? = null, password: String? = null) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncStatus = "Syncing MyAmrita...", errorMessage = null) }
            try {
                val (att, marks) = engine.fetchBoth(
                    attendanceTermId = _uiState.value.selectedAttendanceTermId.ifBlank { null },
                    marksTermId = _uiState.value.selectedMarksTermId.takeIf { it != "default" },
                    email = email,
                    password = password,
                    onStatus = { msg -> _uiState.update { it.copy(syncStatus = msg) } }
                )
                saveStudent(
                    StudentProfile(
                        name = att.student.name.ifBlank { marks.student.name },
                        roll = att.student.roll.ifBlank { marks.student.roll }
                    )
                )
                val now = System.currentTimeMillis()
                val mergedAttByTerm = _uiState.value.attendanceByTerm.toMutableMap().apply {
                    putAll(att.byTerm)
                    if (att.activeTermId.isNotBlank()) put(att.activeTermId, att.subjects)
                }
                val mergedMarksByTerm = _uiState.value.marksByTerm.toMutableMap().apply {
                    putAll(marks.byTerm)
                    if (marks.activeTermId.isNotBlank()) put(marks.activeTermId, marks.rows)
                }

                val prevAtt = _uiState.value.attendanceByTerm[att.activeTermId] ?: _uiState.value.attendanceSubjects
                val prevMarks = _uiState.value.marksByTerm[marks.activeTermId] ?: _uiState.value.rawMarkRows
                val (attDiffMap, newMarkCodes, updatedChangelog) = recordSyncDiffs(
                    prevAtt = prevAtt,
                    newAtt = att.subjects,
                    prevMarks = prevMarks,
                    newMarks = marks.rows,
                    nowMs = now
                )

                withContext(Dispatchers.IO) {
                    prefs.saveAttendanceCache(att.subjects, att.terms, mergedAttByTerm)
                    prefs.lastAttendanceSyncMs = now
                    prefs.lastAttendanceTermId = att.activeTermId

                    prefs.saveMarksCache(marks.rows, marks.terms, mergedMarksByTerm)
                    prefs.lastMarksSyncMs = now
                    prefs.lastMarksTermId = marks.activeTermId
                }

                val groups = buildCourseMarksGroups(marks.rows, marks.activeTermId) { key ->
                    prefs.getCustomMaxMark(key)
                }

                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        attendanceSubjects = att.subjects,
                        attendanceByTerm = mergedAttByTerm,
                        attendanceTerms = att.terms,
                        selectedAttendanceTermId = att.activeTermId,
                        lastAttendanceSyncMs = now,
                        rawMarkRows = marks.rows,
                        marksByTerm = mergedMarksByTerm,
                        courseMarksGroups = groups,
                        marksTerms = marks.terms,
                        selectedMarksTermId = marks.activeTermId,
                        lastMarksSyncMs = now,
                        attendanceDiffsByKey = attDiffMap,
                        newMarkCourseCodes = newMarkCodes,
                        syncChangelog = updatedChangelog
                    )
                }
            } catch (_: PortalAuthRequiredException) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        showLoginDialog = true,
                        pendingSyncAfterLogin = SyncTarget.BOTH
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        errorMessage = e.message ?: "Failed to sync portal data."
                    )
                }
            }
        }
    }

    private fun saveStudent(profile: StudentProfile) {
        if (profile.isEmpty) return
        val name = profile.name.ifBlank { prefs.studentName }
        val roll = profile.roll.ifBlank { prefs.studentRoll }
        prefs.studentName = name
        prefs.studentRoll = roll
        _uiState.update { it.copy(studentName = name, studentRoll = roll) }
    }

    fun syncAumsBengaluru() {
        val appContext = getApplication<Application>().applicationContext
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    syncStatus = "Opening AUMS Bengaluru…",
                    aumsStatusMessage = null,
                    errorMessage = null
                )
            }
            try {
                val result = GeckoPortalCoordinator.launch(
                    context = appContext,
                    mode = "aums",
                    url = AumsConfig.LOGIN_URL
                ).await()

                val rawPayload = result.payload
                if (rawPayload.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncStatus = "",
                            aumsStatusMessage = if (result.cancelled) null else "No AUMS records captured yet. Open Grades, Registration, or Marks in AUMS."
                        )
                    }
                    return@launch
                }

                val now = System.currentTimeMillis()
                val (mergedSnapshot, mergedCount) = mergeAumsRecordsPayload(
                    existing = _uiState.value.aumsSnapshot,
                    payloadJson = rawPayload,
                    nowMs = now
                )

                // Auto-fill missing course credits & grades in GPA calculator from AUMS without clobbering user edits
                val aumsCredits = mergedSnapshot.extractCourseCredits()
                val updatedCredits = _uiState.value.gpaCourseCredits.toMutableMap()
                var newlyAppliedCredits = 0
                aumsCredits.forEach { (code, cr) ->
                    if (!updatedCredits.containsKey(code)) {
                        updatedCredits[code] = cr
                        newlyAppliedCredits++
                    }
                }

                val aumsGrades = mergedSnapshot.extractGradesByCourseCode()
                val updatedGradesByTerm = _uiState.value.gpaGradesByTerm
                    .mapValues { it.value.toMutableMap() }
                    .toMutableMap()
                var newlyAppliedGrades = 0
                val activeGpaTermId = _uiState.value.selectedGpaTermId.ifBlank { _uiState.value.selectedAttendanceTermId }
                val activeTermSubjects = _uiState.value.attendanceByTerm[activeGpaTermId] ?: _uiState.value.attendanceSubjects
                val activeTermCodes = activeTermSubjects
                    .map { edu.amrita.allinone.model.gpaCourseKey(it.courseCode, it.courseName) }
                    .filter { it.isNotBlank() }
                    .toSet()

                if (aumsGrades.isNotEmpty() && activeGpaTermId.isNotBlank()) {
                    val termMap = updatedGradesByTerm.getOrPut(activeGpaTermId) { linkedMapOf() }
                    activeTermCodes.forEach { code ->
                        if (!termMap.containsKey(code)) {
                            aumsGrades[code]?.let {
                                termMap[code] = it
                                newlyAppliedGrades++
                            }
                        }
                    }
                }

                // Auto-fill previous CGPA & completed credits from AUMS (weighted fallback if header CGPA missing)
                val activeHasGraded = updatedGradesByTerm[activeGpaTermId].orEmpty().isNotEmpty()
                val computed = mergedSnapshot.computeCgpaAndCredits(
                    excludeCourseCodes = if (activeHasGraded) activeTermCodes else emptySet()
                )
                var prevCgpa = _uiState.value.gpaPreviousCgpa
                var prevCreds = _uiState.value.gpaPreviousCredits
                if (computed != null) {
                    if (prevCgpa.isBlank()) {
                        prevCgpa = String.format(Locale.US, "%.2f", computed.first)
                    }
                    if (prevCreds.isBlank()) {
                        prevCreds = if (computed.second % 1.0 == 0.0) {
                            computed.second.toInt().toString()
                        } else {
                            String.format(Locale.US, "%.1f", computed.second)
                        }
                    }
                }

                withContext(Dispatchers.IO) {
                    prefs.saveAumsSnapshot(mergedSnapshot)
                    if (newlyAppliedCredits > 0) {
                        prefs.saveGpaCourseCredits(updatedCredits)
                    }
                    if (newlyAppliedGrades > 0) {
                        prefs.saveGpaGradesByTerm(updatedGradesByTerm)
                    }
                    if (prevCgpa != _uiState.value.gpaPreviousCgpa) {
                        prefs.gpaPreviousCgpa = prevCgpa
                    }
                    if (prevCreds != _uiState.value.gpaPreviousCredits) {
                        prefs.gpaPreviousCredits = prevCreds
                    }
                }

                val summaryMsg = buildString {
                    append("AUMS Bengaluru synced ($mergedCount record")
                    if (mergedCount != 1) append("s")
                    append(")")
                    if (newlyAppliedCredits > 0) append(" · $newlyAppliedCredits credits")
                    if (newlyAppliedGrades > 0) append(" · $newlyAppliedGrades grades")
                }

                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        aumsSnapshot = mergedSnapshot,
                        gpaCourseCredits = updatedCredits,
                        gpaGradesByTerm = updatedGradesByTerm,
                        gpaPreviousCgpa = prevCgpa,
                        gpaPreviousCredits = prevCreds,
                        aumsStatusMessage = summaryMsg
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncStatus = "",
                        aumsStatusMessage = e.message ?: "AUMS sync failed."
                    )
                }
            }
        }
    }

    fun applyAumsCreditsToGpa() {
        val snapshot = _uiState.value.aumsSnapshot
        val aumsCredits = snapshot.extractCourseCredits()
        val aumsGrades = snapshot.extractGradesByCourseCode()
        if (aumsCredits.isEmpty() && aumsGrades.isEmpty() && snapshot.currentCgpa.isNullOrBlank()) {
            _uiState.update { it.copy(aumsStatusMessage = "No AUMS credits or grades cached yet.") }
            return
        }
        val updatedCredits = _uiState.value.gpaCourseCredits.toMutableMap().apply {
            putAll(aumsCredits)
        }
        val updatedGradesByTerm = _uiState.value.gpaGradesByTerm
            .mapValues { it.value.toMutableMap() }
            .toMutableMap()
        val activeGpaTermId = _uiState.value.selectedGpaTermId.ifBlank { _uiState.value.selectedAttendanceTermId }
        val activeTermSubjects = _uiState.value.attendanceByTerm[activeGpaTermId] ?: _uiState.value.attendanceSubjects
        val activeTermCodes = activeTermSubjects
            .map { edu.amrita.allinone.model.gpaCourseKey(it.courseCode, it.courseName) }
            .filter { it.isNotBlank() }
            .toSet()

        var appliedGrades = 0
        if (aumsGrades.isNotEmpty() && activeGpaTermId.isNotBlank()) {
            val termMap = updatedGradesByTerm.getOrPut(activeGpaTermId) { linkedMapOf() }
            activeTermCodes.forEach { code ->
                aumsGrades[code]?.let {
                    termMap[code] = it
                    appliedGrades++
                }
            }
        }

        val activeHasGraded = updatedGradesByTerm[activeGpaTermId].orEmpty().isNotEmpty()
        val computed = snapshot.computeCgpaAndCredits(
            excludeCourseCodes = if (activeHasGraded) activeTermCodes else emptySet()
        )
        val nextPrevCgpa = computed?.let { String.format(Locale.US, "%.2f", it.first) }
            ?: snapshot.currentCgpa
            ?: _uiState.value.gpaPreviousCgpa
        val nextPrevCreds = computed?.let {
            if (it.second % 1.0 == 0.0) it.second.toInt().toString()
            else String.format(Locale.US, "%.1f", it.second)
        } ?: _uiState.value.gpaPreviousCredits

        prefs.saveGpaCourseCredits(updatedCredits)
        if (appliedGrades > 0) prefs.saveGpaGradesByTerm(updatedGradesByTerm)
        prefs.gpaPreviousCgpa = nextPrevCgpa
        prefs.gpaPreviousCredits = nextPrevCreds

        _uiState.update {
            it.copy(
                gpaCourseCredits = updatedCredits,
                gpaGradesByTerm = updatedGradesByTerm,
                gpaPreviousCgpa = nextPrevCgpa,
                gpaPreviousCredits = nextPrevCreds,
                aumsStatusMessage = "Applied ${aumsCredits.size} credits, $appliedGrades grades & CGPA ($nextPrevCgpa) from AUMS."
            )
        }
    }

    fun dismissAumsStatus() {
        _uiState.update { it.copy(aumsStatusMessage = null) }
    }

    fun signOutAndClearPortalCache() {
        viewModelScope.launch {
            engine.signOut()
            withContext(Dispatchers.IO) {
                prefs.clearPortalCache()
                prefs.clearAumsSnapshot()
            }
            _uiState.update {
                it.copy(
                    studentName = "",
                    studentRoll = "",
                    attendanceSubjects = emptyList(),
                    attendanceByTerm = emptyMap(),
                    attendanceTerms = emptyList(),
                    selectedAttendanceTermId = "",
                    lastAttendanceSyncMs = 0L,
                    rawMarkRows = emptyList(),
                    marksByTerm = emptyMap(),
                    courseMarksGroups = emptyList(),
                    marksTerms = emptyList(),
                    selectedMarksTermId = "default",
                    lastMarksSyncMs = 0L,
                    aumsSnapshot = AumsSnapshot(),
                    aumsStatusMessage = null,
                    errorMessage = null
                )
            }
        }
    }
}
