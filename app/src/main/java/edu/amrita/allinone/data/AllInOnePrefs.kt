package edu.amrita.allinone.data

import android.content.Context
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.RawMarkRow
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
        get() = prefs.getInt(KEY_SELECTED_TAB, 0).coerceIn(0, 2)
        set(value) = prefs.edit().putInt(KEY_SELECTED_TAB, value.coerceIn(0, 2)).apply()

    var lastAttendanceFilter: String
        get() = prefs.getString(KEY_ATTENDANCE_FILTER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ATTENDANCE_FILTER, value).apply()

    var lastMarksTierFilter: String
        get() = prefs.getString(KEY_MARKS_TIER_FILTER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_MARKS_TIER_FILTER, value).apply()

    var appThemeKey: String
        get() = prefs.getString(KEY_APP_THEME, "miku").orEmpty().ifBlank { "miku" }
        set(value) = prefs.edit().putString(KEY_APP_THEME, value).apply()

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
    }
}
