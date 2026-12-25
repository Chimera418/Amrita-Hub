package edu.amrita.allinone.data

import android.content.Context
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AmritaGrade
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.AumsSnapshot
import edu.amrita.allinone.model.AutoSyncInterval
import edu.amrita.allinone.model.CustomGpaCourse
import edu.amrita.allinone.model.RawMarkRow
import edu.amrita.allinone.model.SyncChangeEntry
import edu.amrita.allinone.model.decodeAumsSnapshot
import edu.amrita.allinone.model.encodeAumsSnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistence for Attendance settings, per-term cached portal scrapes,
 * custom "Count Out Of" max marks overrides, active tab, filters, and expanded course state.
 * Never stores passwords.
 */
class AllInOnePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("amrita_allinone_prefs", Context.MODE_PRIVATE)
    private val maxMarksPrefs = context.getSharedPreferences("amrita_marks_custom_max", Context.MODE_PRIVATE)

    var minAttendancePercent: Int
        get() = prefs.getInt(KEY_MIN_ATTENDANCE, 75).coerceIn(50, 99)
        set(value) = prefs.edit().putInt(KEY_MIN_ATTENDANCE, value.coerceIn(50, 99)).apply()

    var includeMedicalLeave: Boolean
        get() = prefs.getBoolean(KEY_INCLUDE_MEDICAL, false)
        set(value) = prefs.edit().putBoolean(KEY_INCLUDE_MEDICAL, value).apply()

    var studentName: String
        get() = prefs.getString("student_name", "").orEmpty()
        set(value) = prefs.edit().putString("student_name", value).apply()

    var studentRoll: String
        get() = prefs.getString("student_roll", "").orEmpty()
        set(value) = prefs.edit().putString("student_roll", value).apply()

    var lastAttendanceSyncMs: Long
        get() = prefs.getLong(KEY_ATTENDANCE_SYNC_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_ATTENDANCE_SYNC_MS, value).apply()

    var lastMarksSyncMs: Long
        get() = prefs.getLong(KEY_MARKS_SYNC_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_MARKS_SYNC_MS, value).apply()

    var lastMarksTermId: String
        get() = prefs.getString(KEY_MARKS_TERM_ID, "default").orEmpty().ifBlank { "default" }
        set(value) = prefs.edit().putString(KEY_MARKS_TERM_ID, value.ifBlank { "default" }).apply()

    var lastAttendanceTermId: String
        get() = prefs.getString(KEY_ATTENDANCE_TERM_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ATTENDANCE_TERM_ID, value).apply()

    var lastSelectedTab: Int
        get() = prefs.getInt(KEY_SELECTED_TAB, 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt(KEY_SELECTED_TAB, value.coerceIn(0, 3)).apply()

    var lastAttendanceFilter: String
        get() = prefs.getString(KEY_ATTENDANCE_FILTER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ATTENDANCE_FILTER, value).apply()

    var lastMarksTierFilter: String
        get() = prefs.getString(KEY_MARKS_TIER_FILTER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_MARKS_TIER_FILTER, value).apply()

    var appThemeKey: String
        get() = prefs.getString(KEY_APP_THEME, "miku").orEmpty().ifBlank { "miku" }
        set(value) = prefs.edit().putString(KEY_APP_THEME, value).apply()

    var amoledBlack: Boolean
        get() = prefs.getBoolean(KEY_AMOLED_BLACK, false)
        set(value) = prefs.edit().putBoolean(KEY_AMOLED_BLACK, value).apply()

    var uiStyleKey: String
        get() = prefs.getString(KEY_UI_STYLE, "material3").orEmpty().ifBlank { "material3" }
        set(value) = prefs.edit().putString(KEY_UI_STYLE, value).apply()

    var themeModeKey: String
        get() = prefs.getString(KEY_THEME_MODE, "system").orEmpty().ifBlank { "system" }
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value).apply()

    var lastGpaTermId: String
        get() = prefs.getString(KEY_GPA_TERM_ID, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_GPA_TERM_ID, value).apply()

    var gpaPreviousCgpa: String
        get() = prefs.getString(KEY_GPA_PREV_CGPA, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_GPA_PREV_CGPA, value).apply()

    var gpaPreviousCredits: String
        get() = prefs.getString(KEY_GPA_PREV_CREDITS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_GPA_PREV_CREDITS, value).apply()

    var autoSyncIntervalKey: String
        get() = prefs.getString(KEY_AUTO_SYNC_INTERVAL, AutoSyncInterval.OFF.storageKey).orEmpty()
        set(value) = prefs.edit().putString(KEY_AUTO_SYNC_INTERVAL, value).apply()

    var autoSyncCollegeHoursOnly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SYNC_COLLEGE_HOURS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SYNC_COLLEGE_HOURS, value).apply()

    var autoSyncWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SYNC_WIFI_ONLY, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SYNC_WIFI_ONLY, value).apply()

    var notifyShortage: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_SHORTAGE, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_SHORTAGE, value).apply()

    var notifyNewMarks: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_NEW_MARKS, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_NEW_MARKS, value).apply()

    var notifyAttendanceUpdates: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_ATTENDANCE_UPDATES, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_ATTENDANCE_UPDATES, value).apply()

    var expandedCourseCodes: Set<String>
        get() = prefs.getStringSet(KEY_EXPANDED_COURSES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_EXPANDED_COURSES, value).apply()

    fun getCustomMaxMark(storageKey: String): Double? {
        val raw = maxMarksPrefs.getString(storageKey, null) ?: return null
        return raw.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    fun setCustomMaxMark(storageKey: String, value: Double) {
        maxMarksPrefs.edit().putString(storageKey, value.toString()).apply()
    }

    fun removeCustomMaxMark(storageKey: String) {
        maxMarksPrefs.edit().remove(storageKey).apply()
    }

    fun clearAllCustomMaxMarks() {
        maxMarksPrefs.edit().clear().apply()
    }

    fun saveAttendanceCache(
        subjects: List<AttendanceSubject>,
        terms: List<AcademicTermOption>,
        byTerm: Map<String, List<AttendanceSubject>> = emptyMap()
    ) {
        val byTermJson = JSONObject()
        byTerm.forEach { (termId, list) ->
            byTermJson.put(termId, encodeAttendanceList(list))
        }
        prefs.edit()
            .putString(KEY_ATTENDANCE_CACHE, encodeAttendanceList(subjects).toString())
            .putString(KEY_ATTENDANCE_BY_TERM, byTermJson.toString())
            .putString(KEY_ATTENDANCE_TERMS, encodeTerms(terms))
            .apply()
    }

    fun loadAttendanceCache(): Pair<List<AttendanceSubject>, List<AcademicTermOption>> {
        val list = decodeAttendanceList(prefs.getString(KEY_ATTENDANCE_CACHE, null))
        val terms = decodeTerms(prefs.getString(KEY_ATTENDANCE_TERMS, null))
        return list to terms
    }

    fun loadAttendanceByTerm(): Map<String, List<AttendanceSubject>> {
        val raw = prefs.getString(KEY_ATTENDANCE_BY_TERM, null) ?: return emptyMap()
        val out = linkedMapOf<String, List<AttendanceSubject>>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = decodeAttendanceArray(obj.optJSONArray(k))
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return out
    }

    fun saveMarksCache(
        rows: List<RawMarkRow>,
        terms: List<AcademicTermOption>,
        byTerm: Map<String, List<RawMarkRow>> = emptyMap()
    ) {
        val byTermJson = JSONObject()
        byTerm.forEach { (termId, list) ->
            byTermJson.put(termId, encodeMarksList(list))
        }
        prefs.edit()
            .putString(KEY_MARKS_CACHE, encodeMarksList(rows).toString())
            .putString(KEY_MARKS_BY_TERM, byTermJson.toString())
            .putString(KEY_MARKS_TERMS, encodeTerms(terms))
            .apply()
    }

    fun loadMarksCache(): Pair<List<RawMarkRow>, List<AcademicTermOption>> {
        val list = decodeMarksList(prefs.getString(KEY_MARKS_CACHE, null))
        val terms = decodeTerms(prefs.getString(KEY_MARKS_TERMS, null))
        return list to terms
    }

    fun loadMarksByTerm(): Map<String, List<RawMarkRow>> {
        val raw = prefs.getString(KEY_MARKS_BY_TERM, null) ?: return emptyMap()
        val out = linkedMapOf<String, List<RawMarkRow>>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = decodeMarksArray(obj.optJSONArray(k))
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return out
    }

    fun clearPortalCache() {
        prefs.edit()
            .remove(KEY_ATTENDANCE_CACHE)
            .remove(KEY_ATTENDANCE_BY_TERM)
            .remove(KEY_ATTENDANCE_TERMS)
            .remove(KEY_ATTENDANCE_SYNC_MS)
            .remove(KEY_ATTENDANCE_TERM_ID)
            .remove(KEY_MARKS_CACHE)
            .remove(KEY_MARKS_BY_TERM)
            .remove(KEY_MARKS_TERMS)
            .remove(KEY_MARKS_SYNC_MS)
            .remove(KEY_MARKS_TERM_ID)
            .remove("student_name")
            .remove("student_roll")
            .apply()
    }

    private fun encodeAttendanceList(subjects: List<AttendanceSubject>): JSONArray {
        val arr = JSONArray()
        subjects.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("serialNumber", s.serialNumber)
                    put("courseCode", s.courseCode)
                    put("courseName", s.courseName)
                    put("className", s.className)
                    put("faculty", s.faculty)
                    put("total", s.total)
                    put("present", s.present)
                    put("dutyLeave", s.dutyLeave)
                    put("absent", s.absent)
                    put("medical", s.medical)
                    put("portalPercentage", s.portalPercentage)
                }
            )
        }
        return arr
    }

    private fun decodeAttendanceList(raw: String?): List<AttendanceSubject> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            decodeAttendanceArray(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeAttendanceArray(arr: JSONArray?): List<AttendanceSubject> {
        if (arr == null) return emptyList()
        val list = ArrayList<AttendanceSubject>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                AttendanceSubject(
                    serialNumber = o.optString("serialNumber"),
                    courseCode = o.optString("courseCode"),
                    courseName = o.optString("courseName"),
                    className = o.optString("className"),
                    faculty = o.optString("faculty"),
                    total = o.optInt("total"),
                    present = o.optInt("present"),
                    dutyLeave = o.optInt("dutyLeave"),
                    absent = o.optInt("absent"),
                    medical = o.optInt("medical"),
                    portalPercentage = o.optDouble("portalPercentage", 0.0)
                )
            )
        }
        return list
    }

    private fun encodeMarksList(rows: List<RawMarkRow>): JSONArray {
        val arr = JSONArray()
        rows.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("rowIndex", r.rowIndex)
                    put("courseName", r.courseName)
                    put("courseCode", r.courseCode)
                    put("portalMarks", r.portalMarks)
                    put("portalMax", r.portalMax)
                    put("component", r.component)
                    put("examName", r.examName)
                }
            )
        }
        return arr
    }

    private fun decodeMarksList(raw: String?): List<RawMarkRow> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            decodeMarksArray(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeMarksArray(arr: JSONArray?): List<RawMarkRow> {
        if (arr == null) return emptyList()
        val list = ArrayList<RawMarkRow>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                RawMarkRow(
                    rowIndex = o.optInt("rowIndex", i),
                    courseName = o.optString("courseName"),
                    courseCode = o.optString("courseCode"),
                    portalMarks = o.optDouble("portalMarks", 0.0),
                    portalMax = o.optDouble("portalMax", 0.0),
                    component = o.optString("component"),
                    examName = o.optString("examName")
                )
            )
        }
        return list
    }

    private fun encodeTerms(terms: List<AcademicTermOption>): String {
        val arr = JSONArray()
        terms.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("selected", t.selected)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeTerms(raw: String?): List<AcademicTermOption> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = mutableListOf<AcademicTermOption>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    AcademicTermOption(
                        id = o.optString("id"),
                        label = o.optString("label"),
                        selected = o.optBoolean("selected", false)
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out
    }

    fun saveGpaCourseCredits(credits: Map<String, Double>) {
        val obj = JSONObject()
        credits.forEach { (k, v) -> if (v.isFinite() && v >= 0.0) obj.put(k, v) }
        prefs.edit().putString(KEY_GPA_CREDITS_JSON, obj.toString()).apply()
    }

    fun loadGpaCourseCredits(): Map<String, Double> {
        val raw = prefs.getString(KEY_GPA_CREDITS_JSON, null) ?: return emptyMap()
        val out = linkedMapOf<String, Double>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optDouble(k, -1.0)
                if (v.isFinite() && v >= 0.0) out[k] = v
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return out
    }

    fun saveGpaGradesByTerm(byTerm: Map<String, Map<String, AmritaGrade>>) {
        val root = JSONObject()
        byTerm.forEach { (termId, map) ->
            val termObj = JSONObject()
            map.forEach { (courseKey, grade) -> termObj.put(courseKey, grade.name) }
            root.put(termId, termObj)
        }
        prefs.edit().putString(KEY_GPA_GRADES_BY_TERM_JSON, root.toString()).apply()
    }

    fun loadGpaGradesByTerm(): Map<String, Map<String, AmritaGrade>> {
        val raw = prefs.getString(KEY_GPA_GRADES_BY_TERM_JSON, null) ?: return emptyMap()
        val out = linkedMapOf<String, Map<String, AmritaGrade>>()
        try {
            val root = JSONObject(raw)
            val termKeys = root.keys()
            while (termKeys.hasNext()) {
                val tid = termKeys.next()
                val termObj = root.optJSONObject(tid) ?: continue
                val map = linkedMapOf<String, AmritaGrade>()
                val cKeys = termObj.keys()
                while (cKeys.hasNext()) {
                    val ck = cKeys.next()
                    val grade = AmritaGrade.fromNameOrLabel(termObj.optString(ck))
                    if (grade != null) map[ck] = grade
                }
                if (map.isNotEmpty()) out[tid] = map
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return out
    }

    fun saveGpaCustomCoursesByTerm(byTerm: Map<String, List<CustomGpaCourse>>) {
        val root = JSONObject()
        byTerm.forEach { (termId, list) ->
            val arr = JSONArray()
            list.forEach { c ->
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("termId", c.termId)
                        put("courseCode", c.courseCode)
                        put("courseName", c.courseName)
                        put("credits", c.credits)
                    }
                )
            }
            root.put(termId, arr)
        }
        prefs.edit().putString(KEY_GPA_CUSTOM_COURSES_JSON, root.toString()).apply()
    }

    fun loadGpaCustomCoursesByTerm(): Map<String, List<CustomGpaCourse>> {
        val raw = prefs.getString(KEY_GPA_CUSTOM_COURSES_JSON, null) ?: return emptyMap()
        val out = linkedMapOf<String, List<CustomGpaCourse>>()
        try {
            val root = JSONObject(raw)
            val termKeys = root.keys()
            while (termKeys.hasNext()) {
                val tid = termKeys.next()
                val arr = root.optJSONArray(tid) ?: continue
                val list = ArrayList<CustomGpaCourse>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    if (id.isEmpty()) continue
                    list.add(
                        CustomGpaCourse(
                            id = id,
                            termId = o.optString("termId", tid),
                            courseCode = o.optString("courseCode"),
                            courseName = o.optString("courseName"),
                            credits = o.optDouble("credits", 3.0).takeIf { it.isFinite() && it >= 0.0 } ?: 3.0
                        )
                    )
                }
                if (list.isNotEmpty()) out[tid] = list
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return out
    }

    fun loadSyncChangelog(): List<SyncChangeEntry> {
        val raw = prefs.getString(KEY_SYNC_CHANGELOG_JSON, null) ?: return emptyList()
        val out = mutableListOf<SyncChangeEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    SyncChangeEntry(
                        timestampMs = o.optLong("timestampMs", 0L),
                        category = o.optString("category", "attendance"),
                        title = o.optString("title"),
                        detail = o.optString("detail")
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out
    }

    fun appendSyncChangelog(newEntries: List<SyncChangeEntry>): List<SyncChangeEntry> {
        if (newEntries.isEmpty()) return loadSyncChangelog()
        val combined = (newEntries + loadSyncChangelog()).take(40)
        val arr = JSONArray()
        combined.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("timestampMs", e.timestampMs)
                    put("category", e.category)
                    put("title", e.title)
                    put("detail", e.detail)
                }
            )
        }
        prefs.edit().putString(KEY_SYNC_CHANGELOG_JSON, arr.toString()).apply()
        return combined
    }

    fun clearSyncChangelog() {
        prefs.edit().remove(KEY_SYNC_CHANGELOG_JSON).apply()
    }

    fun saveAumsSnapshot(snapshot: AumsSnapshot) {
        prefs.edit().putString(KEY_AUMS_SNAPSHOT_JSON, encodeAumsSnapshot(snapshot)).apply()
    }

    fun loadAumsSnapshot(): AumsSnapshot {
        return decodeAumsSnapshot(prefs.getString(KEY_AUMS_SNAPSHOT_JSON, null))
    }

    fun clearAumsSnapshot() {
        prefs.edit().remove(KEY_AUMS_SNAPSHOT_JSON).apply()
    }

    /** Exports local user customizations (GPA credits/grades/custom courses, custom max marks, preferences). Never includes passwords or cookies. */
    fun exportBackupJson(): String {
        val customMaxObj = JSONObject()
        maxMarksPrefs.all.forEach { (k, v) ->
            if (v is String && v.toDoubleOrNull() != null) {
                customMaxObj.put(k, v)
            }
        }
        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("minAttendancePercent", minAttendancePercent)
            put("includeMedicalLeave", includeMedicalLeave)
            put("appThemeKey", appThemeKey)
            put("amoledBlack", amoledBlack)
            put("autoSyncIntervalKey", autoSyncIntervalKey)
            put("autoSyncCollegeHoursOnly", autoSyncCollegeHoursOnly)
            put("autoSyncWifiOnly", autoSyncWifiOnly)
            put("notifyShortage", notifyShortage)
            put("notifyNewMarks", notifyNewMarks)
            put("notifyAttendanceUpdates", notifyAttendanceUpdates)
            put("gpaPreviousCgpa", gpaPreviousCgpa)
            put("gpaPreviousCredits", gpaPreviousCredits)
            put("gpaCreditsJson", prefs.getString(KEY_GPA_CREDITS_JSON, "{}") ?: "{}")
            put("gpaGradesByTermJson", prefs.getString(KEY_GPA_GRADES_BY_TERM_JSON, "{}") ?: "{}")
            put("gpaCustomCoursesJson", prefs.getString(KEY_GPA_CUSTOM_COURSES_JSON, "{}") ?: "{}")
            put("customMaxMarks", customMaxObj)
        }
        return root.toString(2)
    }

    /** Restores local user customizations from an exported backup JSON string. */
    fun importBackupJson(rawJson: String): Result<String> {
        return try {
            val root = JSONObject(rawJson)
            if (!root.has("schemaVersion")) {
                return Result.failure(IllegalArgumentException("Not a valid Amrita Hub backup file."))
            }
            val editor = prefs.edit()
            if (root.has("minAttendancePercent")) {
                editor.putInt(KEY_MIN_ATTENDANCE, root.optInt("minAttendancePercent", 75).coerceIn(50, 99))
            }
            if (root.has("includeMedicalLeave")) {
                editor.putBoolean(KEY_INCLUDE_MEDICAL, root.optBoolean("includeMedicalLeave", false))
            }
            if (root.has("appThemeKey")) {
                editor.putString(KEY_APP_THEME, root.optString("appThemeKey", "miku").ifBlank { "miku" })
            }
            if (root.has("amoledBlack")) {
                editor.putBoolean(KEY_AMOLED_BLACK, root.optBoolean("amoledBlack", false))
            }
            if (root.has("autoSyncIntervalKey")) {
                editor.putString(KEY_AUTO_SYNC_INTERVAL, root.optString("autoSyncIntervalKey", AutoSyncInterval.OFF.storageKey))
            }
            if (root.has("autoSyncCollegeHoursOnly")) {
                editor.putBoolean(KEY_AUTO_SYNC_COLLEGE_HOURS, root.optBoolean("autoSyncCollegeHoursOnly", true))
            }
            if (root.has("autoSyncWifiOnly")) {
                editor.putBoolean(KEY_AUTO_SYNC_WIFI_ONLY, root.optBoolean("autoSyncWifiOnly", false))
            }
            if (root.has("notifyShortage")) {
                editor.putBoolean(KEY_NOTIFY_SHORTAGE, root.optBoolean("notifyShortage", false))
            }
            if (root.has("notifyNewMarks")) {
                editor.putBoolean(KEY_NOTIFY_NEW_MARKS, root.optBoolean("notifyNewMarks", false))
            }
            if (root.has("notifyAttendanceUpdates")) {
                editor.putBoolean(KEY_NOTIFY_ATTENDANCE_UPDATES, root.optBoolean("notifyAttendanceUpdates", false))
            }
            if (root.has("gpaPreviousCgpa")) {
                editor.putString(KEY_GPA_PREV_CGPA, root.optString("gpaPreviousCgpa", ""))
            }
            if (root.has("gpaPreviousCredits")) {
                editor.putString(KEY_GPA_PREV_CREDITS, root.optString("gpaPreviousCredits", ""))
            }
            root.optString("gpaCreditsJson").takeIf { it.isNotBlank() }?.let {
                JSONObject(it) // validate JSON
                editor.putString(KEY_GPA_CREDITS_JSON, it)
            }
            root.optString("gpaGradesByTermJson").takeIf { it.isNotBlank() }?.let {
                JSONObject(it)
                editor.putString(KEY_GPA_GRADES_BY_TERM_JSON, it)
            }
            root.optString("gpaCustomCoursesJson").takeIf { it.isNotBlank() }?.let {
                JSONObject(it)
                editor.putString(KEY_GPA_CUSTOM_COURSES_JSON, it)
            }
            editor.apply()

            var restoredMaxCount = 0
            val maxObj = root.optJSONObject("customMaxMarks")
            if (maxObj != null) {
                val maxEditor = maxMarksPrefs.edit().clear()
                val keys = maxObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = maxObj.optString(k)
                    if (v.toDoubleOrNull()?.let { it.isFinite() && it > 0.0 } == true) {
                        maxEditor.putString(k, v)
                        restoredMaxCount++
                    }
                }
                maxEditor.apply()
            }
            val creditsCount = loadGpaCourseCredits().size
            Result.success("Restored backup ($creditsCount course credits, $restoredMaxCount mark weights).")
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.message ?: "Invalid backup JSON."))
        }
    }

    companion object {
        private const val KEY_MIN_ATTENDANCE = "min_attendance_pct"
        private const val KEY_INCLUDE_MEDICAL = "include_medical_leave"
        private const val KEY_ATTENDANCE_CACHE = "attendance_cache_json"
        private const val KEY_ATTENDANCE_BY_TERM = "attendance_by_term_json"
        private const val KEY_ATTENDANCE_TERMS = "attendance_terms_json"
        private const val KEY_ATTENDANCE_SYNC_MS = "attendance_sync_ms"
        private const val KEY_ATTENDANCE_TERM_ID = "attendance_term_id"
        private const val KEY_MARKS_CACHE = "marks_cache_json"
        private const val KEY_MARKS_BY_TERM = "marks_by_term_json"
        private const val KEY_MARKS_TERMS = "marks_terms_json"
        private const val KEY_MARKS_SYNC_MS = "marks_sync_ms"
        private const val KEY_MARKS_TERM_ID = "marks_term_id"
        private const val KEY_EXPANDED_COURSES = "expanded_course_codes"
        private const val KEY_SELECTED_TAB = "selected_tab_index"
        private const val KEY_ATTENDANCE_FILTER = "attendance_status_filter"
        private const val KEY_MARKS_TIER_FILTER = "marks_tier_filter"
        private const val KEY_APP_THEME = "app_theme_style"
        private const val KEY_AMOLED_BLACK = "app_amoled_black"
        private const val KEY_UI_STYLE = "app_ui_style"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_GPA_TERM_ID = "gpa_term_id"
        private const val KEY_GPA_PREV_CGPA = "gpa_prev_cgpa"
        private const val KEY_GPA_PREV_CREDITS = "gpa_prev_credits"
        private const val KEY_GPA_CREDITS_JSON = "gpa_credits_json"
        private const val KEY_GPA_GRADES_BY_TERM_JSON = "gpa_grades_by_term_json"
        private const val KEY_GPA_CUSTOM_COURSES_JSON = "gpa_custom_courses_json"
        private const val KEY_AUTO_SYNC_INTERVAL = "auto_sync_interval_key"
        private const val KEY_AUTO_SYNC_COLLEGE_HOURS = "auto_sync_college_hours"
        private const val KEY_AUTO_SYNC_WIFI_ONLY = "auto_sync_wifi_only"
        private const val KEY_NOTIFY_SHORTAGE = "notify_shortage"
        private const val KEY_NOTIFY_NEW_MARKS = "notify_new_marks"
        private const val KEY_NOTIFY_ATTENDANCE_UPDATES = "notify_attendance_updates"
        private const val KEY_SYNC_CHANGELOG_JSON = "sync_changelog_json"
        private const val KEY_AUMS_SNAPSHOT_JSON = "aums_blr_snapshot_json"
    }
}
