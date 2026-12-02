package edu.amrita.allinone.engine

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.RawMarkRow
import edu.amrita.allinone.model.splitCourseCodeAndName

class PortalAuthRequiredException(message: String = "Please sign in to MyAmrita to fetch your data.") : Exception(message)

data class StudentProfile(val name: String = "", val roll: String = "") {
    val isEmpty get() = name.isBlank() && roll.isBlank()
}

data class AttendanceFetchResult(
    val subjects: List<AttendanceSubject>,
    val terms: List<AcademicTermOption>,
    val activeTermId: String,
    val byTerm: Map<String, List<AttendanceSubject>> = emptyMap(),
    val student: StudentProfile = StudentProfile()
)

data class MarksFetchResult(
    val rows: List<RawMarkRow>,
    val terms: List<AcademicTermOption>,
    val activeTermId: String,
    val byTerm: Map<String, List<RawMarkRow>> = emptyMap(),
    val student: StudentProfile = StudentProfile()
)

/** Opens the portal in WebView (with androidx.webkit) and receives all-semester JSON from the local JS bridge. */
class AmritaPortalEngine(private val context: Context) {
    companion object {
        const val PORTAL_HOME_URL = "https://students.amrita.edu/client/index"
        const val ATTENDANCE_URL = "https://students.amrita.edu/client/class-attendance"
        const val MARKS_URL = "https://students.amrita.edu/client/mark"
    }

    suspend fun signOut() = withContext(Dispatchers.Main) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    suspend fun fetchAttendance(
        termId: String? = null,
        email: String? = null,
        password: String? = null,
        onStatus: (String) -> Unit = {}
    ): AttendanceFetchResult {
        onStatus("Opening MyAmrita to sync all semesters...")
        val result = GeckoPortalCoordinator.launch(context, "attendance", buildTermUrl(ATTENDANCE_URL, termId)).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to fetch your attendance.")
        }
        onStatus("Parsing attendance for all semesters...")
        return withContext(Dispatchers.Default) {
            parseAttendance(JSONObject(result.payload))
        }
    }

    suspend fun fetchMarks(
        termId: String? = null,
        email: String? = null,
        password: String? = null,
        onStatus: (String) -> Unit = {}
    ): MarksFetchResult {
        onStatus("Opening MyAmrita to sync marks...")
        val result = GeckoPortalCoordinator.launch(context, "marks", buildTermUrl(MARKS_URL, termId)).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to fetch your marks.")
        }
        onStatus("Parsing marks for all semesters...")
        return withContext(Dispatchers.Default) {
            parseMarks(JSONObject(result.payload))
        }
    }

    suspend fun fetchBoth(
        attendanceTermId: String? = null,
        marksTermId: String? = null,
        email: String? = null,
        password: String? = null,
        onStatus: (String) -> Unit = {}
    ): Pair<AttendanceFetchResult, MarksFetchResult> {
        onStatus("Opening MyAmrita to sync attendance & marks...")
        val attUrl = buildTermUrl(ATTENDANCE_URL, attendanceTermId)
        val marksUrl = buildTermUrl(MARKS_URL, marksTermId)
        val result = GeckoPortalCoordinator.launch(context, "both", attUrl, marksUrl).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to sync attendance and marks.")
        }
        onStatus("Parsing attendance & marks...")
        return withContext(Dispatchers.Default) {
            val combined = JSONObject(result.payload)
            val attObj = combined.optJSONObject("attendance")
                ?: throw PortalAuthRequiredException("Could not read attendance data.")
            val marksObj = combined.optJSONObject("marks")
                ?: throw PortalAuthRequiredException("Could not read marks data.")
            parseAttendance(attObj) to parseMarks(marksObj)
        }
    }

    private fun buildTermUrl(baseUrl: String, termId: String?): String {
        val clean = termId?.trim().orEmpty()
        return if (clean.isNotEmpty() && clean != "default") "$baseUrl?academic_term_id=$clean" else baseUrl
    }

    private fun parseAttendanceRows(rows: JSONArray?): List<AttendanceSubject> {
        if (rows == null) return emptyList()
        val subjects = mutableListOf<AttendanceSubject>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            if (row.length() < 9) continue
            val n = row.length()
            try {
                val total = row.optString(n - 6).trim().toInt()
                val present = row.optString(n - 5).trim().toInt()
                val dutyLeave = row.optString(n - 4).trim().toInt()
                val absent = row.optString(n - 3).trim().toInt()
                val percentage = row.optString(n - 2).trim().toDouble()
                if (total <= 0) continue
                val course = row.optString(2).split(Regex("\\s*\\n\\s*"), limit = 2)
                val (parsedCode, parsedName) = splitCourseCodeAndName(
                    course.firstOrNull().orEmpty(),
                    course.getOrNull(1) ?: course.firstOrNull().orEmpty()
                )
                subjects += AttendanceSubject(
                    serialNumber = row.optString(0),
                    courseCode = parsedCode,
                    courseName = parsedName,
                    className = row.optString(1),
                    faculty = row.optString(n - 7),
                    total = total,
                    present = present,
                    dutyLeave = dutyLeave,
                    absent = absent,
                    medical = if (n >= 10) row.optString(n - 1).toIntOrNull() ?: 0 else 0,
                    portalPercentage = percentage
                )
            } catch (_: NumberFormatException) {
            }
        }
        return subjects
    }

    private fun parseAttendance(obj: JSONObject): AttendanceFetchResult {
        val activeId = obj.optString("activeId").ifBlank { activeTermId(obj) }
        val currentSubjects = parseAttendanceRows(obj.optJSONArray("rows"))
        val byTerm = linkedMapOf<String, List<AttendanceSubject>>()
        val byTermObj = obj.optJSONObject("byTerm")
        if (byTermObj != null) {
            val keys = byTermObj.keys()
            while (keys.hasNext()) {
                val termKey = keys.next()
                byTerm[termKey] = parseAttendanceRows(byTermObj.optJSONArray(termKey))
            }
        }
        if (activeId.isNotBlank() && !byTerm.containsKey(activeId)) {
            byTerm[activeId] = currentSubjects
        }
        return AttendanceFetchResult(
            subjects = currentSubjects,
            terms = parseTerms(obj),
            activeTermId = activeId,
            byTerm = byTerm,
            student = parseStudent(obj)
        )
    }

    private fun parseStudent(obj: JSONObject): StudentProfile {
        val s = obj.optJSONObject("student") ?: return StudentProfile()
        return StudentProfile(s.optString("name").trim(), s.optString("roll").trim())
    }

    private fun parseMarksRows(rows: JSONArray?): List<RawMarkRow> {
        if (rows == null) return emptyList()
        val output = mutableListOf<RawMarkRow>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            if (row.length() < 6) continue
            output += RawMarkRow(
                rowIndex = i,
                courseName = row.optString(0),
                courseCode = row.optString(1),
                portalMarks = row.optString(2).toDoubleOrNull() ?: 0.0,
                portalMax = row.optString(3).toDoubleOrNull() ?: 0.0,
                component = row.optString(4),
                examName = row.optString(5)
            )
        }
        return output
    }

    private fun parseMarks(obj: JSONObject): MarksFetchResult {
        val activeId = obj.optString("activeId").ifBlank { activeTermId(obj) }.ifBlank { "default" }
        val currentRows = parseMarksRows(obj.optJSONArray("rows"))
        val byTerm = linkedMapOf<String, List<RawMarkRow>>()
        val byTermObj = obj.optJSONObject("byTerm")
        if (byTermObj != null) {
            val keys = byTermObj.keys()
            while (keys.hasNext()) {
                val termKey = keys.next()
                byTerm[termKey] = parseMarksRows(byTermObj.optJSONArray(termKey))
            }
        }
        if (activeId.isNotBlank() && !byTerm.containsKey(activeId)) {
            byTerm[activeId] = currentRows
        }
        return MarksFetchResult(
            rows = currentRows,
            terms = parseTerms(obj),
            activeTermId = activeId,
            byTerm = byTerm,
            student = parseStudent(obj)
        )
    }

    private fun parseTerms(obj: JSONObject): List<AcademicTermOption> {
        val names = obj.optJSONArray("terms") ?: JSONArray()
        val ids = obj.optJSONArray("ids") ?: JSONArray()
        val selected = obj.optInt("sel", -1)
        return buildList {
            for (i in 0 until names.length()) {
                add(AcademicTermOption(ids.optString(i), names.optString(i), i == selected))
            }
        }
    }

    private fun activeTermId(obj: JSONObject): String {
        val ids = obj.optJSONArray("ids") ?: return ""
        val selected = obj.optInt("sel", -1)
        return if (selected in 0 until ids.length()) ids.optString(selected) else ""
    }
}
