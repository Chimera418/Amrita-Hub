package edu.amrita.allinone.engine

import android.content.Context
import android.webkit.CookieManager
import edu.amrita.allinone.model.AcademicTermOption
import edu.amrita.allinone.model.AttendanceSubject
import edu.amrita.allinone.model.RawMarkRow
import edu.amrita.allinone.model.splitCourseCodeAndName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale
import java.util.concurrent.TimeUnit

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

/**
 * Portal sync engine:
 * 1. Tries fast silent HTTP sync (OkHttp + Jsoup) using existing WebView session cookies (~1s, zero UI flash).
 * 2. Falls back to PortalBrowserActivity (WebView + JS bridge) when session cookies are missing or expired.
 */
class AmritaPortalEngine(private val context: Context) {
    companion object {
        const val PORTAL_HOME_URL = "https://students.amrita.edu/client/index"
        const val ATTENDANCE_URL = "https://students.amrita.edu/client/class-attendance"
        const val MARKS_URL = "https://students.amrita.edu/client/mark"
        private const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36"

        private val ROLL_RE = Regex("""\b[A-Za-z]{2}\.[A-Za-z]{2}\.[A-Za-z0-9]{2,}\d{2,}\b""")
        private val TERM_LABEL_RE = Regex("""20\d{2}|spring|fall|odd|even""", RegexOption.IGNORE_CASE)
        private val BLOCKED_NAME_SUBS = listOf(
            "amrita", "vishwa", "vidyapeetham", "university", "portal", "attendance", "feedback",
            "dashboard", "password", "logout", "sign out", "sign in", "login", "notification",
            "timetable", "registration", "examination", "academic term", "semester", "department",
            "school of", "engineering", "computing", "copyright", "profile", "settings", "menu"
        )
    }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun signOut() = withContext(Dispatchers.Main) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    private suspend fun getPortalCookies(): String? = withContext(Dispatchers.Main) {
        runCatching {
            CookieManager.getInstance().getCookie("https://students.amrita.edu")?.trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun fetchAuthenticatedDoc(url: String, cookies: String): Document? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Cookie", cookies)
                .header("User-Agent", CHROME_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val finalUrl = resp.request.url.toString().lowercase(Locale.ROOT)
                if (!finalUrl.contains("students.amrita.edu/client/") ||
                    finalUrl.contains("login") ||
                    finalUrl.contains("signin") ||
                    finalUrl.contains("auth")
                ) {
                    return null
                }
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return null
                val lower = html.lowercase(Locale.ROOT)
                if ("login.microsoftonline.com" in lower && "loginfmt" in lower) return null
                Jsoup.parse(html, resp.request.url.toString())
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Silent-only Attendance fetch (returns null if session expired / no cookies). */
    suspend fun tryFetchAttendanceSilent(termId: String? = null): AttendanceFetchResult? {
        val cookies = getPortalCookies() ?: return null
        return withContext(Dispatchers.IO) {
            val doc = fetchAuthenticatedDoc(buildTermUrl(ATTENDANCE_URL, termId), cookies) ?: return@withContext null
            val terms = extractTermsFromDoc(doc)
            val currentSubjects = extractAttendanceFromDoc(doc)
            if (currentSubjects.isEmpty() && terms.isEmpty()) return@withContext null

            val activeId = terms.firstOrNull { it.selected }?.id
                ?: termId?.takeIf { it.isNotBlank() }
                ?: terms.firstOrNull()?.id
                ?: ""

            val byTerm = linkedMapOf<String, List<AttendanceSubject>>()
            if (activeId.isNotBlank()) byTerm[activeId] = currentSubjects

            val otherIds = terms.map { it.id }.filter { it.isNotBlank() && it != activeId }
            val fetchedOthers = coroutineScope {
                otherIds.map { tid ->
                    async(Dispatchers.IO) {
                        val termDoc = fetchAuthenticatedDoc(buildTermUrl(ATTENDANCE_URL, tid), cookies)
                        tid to (termDoc?.let { extractAttendanceFromDoc(it) })
                    }
                }.awaitAll()
            }
            fetchedOthers.forEach { (tid, rows) ->
                if (rows != null) byTerm[tid] = rows
            }

            val student = extractStudentSilent(doc, cookies)
            AttendanceFetchResult(
                subjects = currentSubjects,
                terms = terms,
                activeTermId = activeId,
                byTerm = byTerm,
                student = student
            )
        }
    }

    /** Silent-only Marks fetch (returns null if session expired / no cookies). */
    suspend fun tryFetchMarksSilent(termId: String? = null): MarksFetchResult? {
        val cookies = getPortalCookies() ?: return null
        return withContext(Dispatchers.IO) {
            val doc = fetchAuthenticatedDoc(buildTermUrl(MARKS_URL, termId), cookies) ?: return@withContext null
            val terms = extractTermsFromDoc(doc)
            val currentRows = extractMarksFromDoc(doc)
            if (currentRows.isEmpty() && terms.isEmpty()) return@withContext null

            val activeId = (terms.firstOrNull { it.selected }?.id
                ?: termId?.takeIf { it.isNotBlank() && it != "default" }
                ?: terms.firstOrNull()?.id
                ?: "default").ifBlank { "default" }

            val byTerm = linkedMapOf<String, List<RawMarkRow>>()
            byTerm[activeId] = currentRows

            val otherIds = terms.map { it.id }.filter { it.isNotBlank() && it != activeId }
            val fetchedOthers = coroutineScope {
                otherIds.map { tid ->
                    async(Dispatchers.IO) {
                        val termDoc = fetchAuthenticatedDoc(buildTermUrl(MARKS_URL, tid), cookies)
                        tid to (termDoc?.let { extractMarksFromDoc(it) })
                    }
                }.awaitAll()
            }
            fetchedOthers.forEach { (tid, rows) ->
                if (rows != null) byTerm[tid] = rows
            }

            val student = extractStudentSilent(doc, cookies)
            MarksFetchResult(
                rows = currentRows,
                terms = terms,
                activeTermId = activeId,
                byTerm = byTerm,
                student = student
            )
        }
    }

    /** Silent-only combined Attendance & Marks fetch for WorkManager & quiet app-open sync. */
    suspend fun tryFetchBothSilent(
        attendanceTermId: String? = null,
        marksTermId: String? = null
    ): Pair<AttendanceFetchResult, MarksFetchResult>? {
        val cookies = getPortalCookies() ?: return null
        return coroutineScope {
            val attDef = async { tryFetchAttendanceSilent(attendanceTermId) }
            val marksDef = async { tryFetchMarksSilent(marksTermId) }
            val att = attDef.await()
            val marks = marksDef.await()
            if (att != null && marks != null) att to marks else null
        }
    }

    suspend fun fetchAttendance(
        termId: String? = null,
        email: String? = null,
        password: String? = null,
        onStatus: (String) -> Unit = {}
    ): AttendanceFetchResult {
        onStatus("Syncing attendance silently…")
        tryFetchAttendanceSilent(termId)?.let { return it }

        onStatus("Opening MyAmrita to sync all semesters…")
        val result = GeckoPortalCoordinator.launch(context, "attendance", buildTermUrl(ATTENDANCE_URL, termId)).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to fetch your attendance.")
        }
        onStatus("Parsing attendance for all semesters…")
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
        onStatus("Syncing marks silently…")
        tryFetchMarksSilent(termId)?.let { return it }

        onStatus("Opening MyAmrita to sync marks…")
        val result = GeckoPortalCoordinator.launch(context, "marks", buildTermUrl(MARKS_URL, termId)).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to fetch your marks.")
        }
        onStatus("Parsing marks for all semesters…")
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
        onStatus("Syncing MyAmrita silently…")
        tryFetchBothSilent(attendanceTermId, marksTermId)?.let { return it }

        onStatus("Opening MyAmrita to sync attendance & marks…")
        val attUrl = buildTermUrl(ATTENDANCE_URL, attendanceTermId)
        val marksUrl = buildTermUrl(MARKS_URL, marksTermId)
        val result = GeckoPortalCoordinator.launch(context, "both", attUrl, marksUrl).await()
        if (result.cancelled || result.payload.isNullOrBlank()) {
            throw PortalAuthRequiredException("Sign in to MyAmrita to sync attendance and marks.")
        }
        onStatus("Parsing attendance & marks…")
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

    // ---- Jsoup HTML Parsers (Silent HTTP Sync) ----

    private fun extractTermsFromDoc(doc: Document): List<AcademicTermOption> {
        val select = doc.selectFirst("select[name*='term' i], select[id*='term' i]")
            ?: doc.select("select").firstOrNull { sel ->
                sel.select("option").any { opt -> TERM_LABEL_RE.containsMatchIn(opt.text()) }
            }
            ?: return emptyList()

        val options = select.select("option")
        val out = mutableListOf<AcademicTermOption>()
        var anySelected = false
        for (opt in options) {
            val id = opt.attr("value").trim()
            if (id.isEmpty()) continue
            val isSel = opt.hasAttr("selected")
            if (isSel) anySelected = true
            out += AcademicTermOption(id = id, label = opt.text().trim(), selected = isSel)
        }
        if (!anySelected && out.isNotEmpty()) {
            out[0] = out[0].copy(selected = true)
        }
        return out
    }

    private fun extractAttendanceFromDoc(doc: Document): List<AttendanceSubject> {
        val tables = doc.select("#home_tab table, table[class*='attendance'], .table-responsive table, table.table, table")
        val seen = linkedSetOf<org.jsoup.nodes.Element>()
        for (table in tables) {
            if (!seen.add(table)) continue
            val subjects = mutableListOf<AttendanceSubject>()
            for (tr in table.select("tr")) {
                val cells = tr.select("th, td").map { it.wholeText().trim().ifBlank { it.text().trim() } }
                if (cells.size < 9) continue
                val n = cells.size
                val totalStr = cells[n - 6].trim()
                if (!totalStr.all { it.isDigit() } || totalStr.isEmpty()) continue
                try {
                    val total = totalStr.toInt()
                    val present = cells[n - 5].trim().toInt()
                    val dutyLeave = cells[n - 4].trim().toInt()
                    val absent = cells[n - 3].trim().toInt()
                    val percentage = cells[n - 2].trim().toDouble()
                    if (total <= 0) continue
                    val courseParts = cells[2].split(Regex("\\s*\\n\\s*"), limit = 2)
                    val (parsedCode, parsedName) = splitCourseCodeAndName(
                        courseParts.firstOrNull().orEmpty(),
                        courseParts.getOrNull(1) ?: courseParts.firstOrNull().orEmpty()
                    )
                    subjects += AttendanceSubject(
                        serialNumber = cells[0].trim(),
                        courseCode = parsedCode,
                        courseName = parsedName,
                        className = cells[1].trim(),
                        faculty = cells[n - 7].trim(),
                        total = total,
                        present = present,
                        dutyLeave = dutyLeave,
                        absent = absent,
                        medical = if (n >= 10) cells[n - 1].trim().toIntOrNull() ?: 0 else 0,
                        portalPercentage = percentage
                    )
                } catch (_: NumberFormatException) {
                }
            }
            if (subjects.isNotEmpty()) return subjects
        }
        return emptyList()
    }

    private fun extractMarksFromDoc(doc: Document): List<RawMarkRow> {
        val headerRe = Regex("^(course|sl\\.?\\s*no|#)", RegexOption.IGNORE_CASE)
        for (table in doc.select("table")) {
            val bodyTrs = table.select("tbody tr")
            val trs = if (bodyTrs.isNotEmpty()) bodyTrs else table.select("tr").drop(1)
            val rows = mutableListOf<RawMarkRow>()
            trs.forEachIndexed { idx, tr ->
                val cells = tr.select("td, th").map { it.text().trim() }
                if (cells.size < 6) return@forEachIndexed
                if (headerRe.containsMatchIn(cells[0])) return@forEachIndexed
                rows += RawMarkRow(
                    rowIndex = idx,
                    courseName = cells[0],
                    courseCode = cells[1],
                    portalMarks = cells[2].toDoubleOrNull() ?: 0.0,
                    portalMax = cells[3].toDoubleOrNull() ?: 0.0,
                    component = cells[4],
                    examName = cells[5]
                )
            }
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    private fun cleanCandidateName(raw: String?): String {
        val cleaned = (raw ?: "")
            .replace(ROLL_RE, " ")
            .replace(Regex("""\b(?:welcome(?:\s+back)?|hello|hi|student\s*name|full\s*name|name|logout|sign\s*out|profile)\b\s*[,:\-!]*""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[^A-Za-z .'\-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '-', '\'')
        if (cleaned.length !in 2..60) return ""
        if (Regex("""^(?:dr|prof|mr|mrs|ms)\.?\s+""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)) return ""
        val words = cleaned.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 6) return ""
        val lower = cleaned.lowercase(Locale.ROOT)
        if (BLOCKED_NAME_SUBS.any { it in lower }) return ""
        return cleaned
    }

    private fun extractStudentFromDoc(doc: Document): StudentProfile {
        val bodyText = doc.body()?.text().orEmpty()
        val roll = ROLL_RE.find(bodyText)?.value?.uppercase(Locale.ROOT)
            ?: ROLL_RE.find(doc.html())?.value?.uppercase(Locale.ROOT)
            ?: ""

        var name = ""
        val sels = listOf(
            "[class*='student-name' i]", "[id*='studentName' i]", "[class*='user-name' i]",
            "[class*='profile-name' i]", ".user-panel .info", ".user-header", ".user-info",
            ".profile-usertitle-name", "header [class*='user' i]", ".navbar [class*='user' i]"
        )
        for (sel in sels) {
            for (el in doc.select(sel)) {
                val c = cleanCandidateName(el.text())
                if (c.isNotBlank()) {
                    name = c
                    break
                }
            }
            if (name.isNotBlank()) break
        }
        if (name.isBlank()) {
            val m = Regex("""(?:Welcome(?:\s+back)?|Hello|Hi)\s*[,:\-!]?\s+([A-Za-z][A-Za-z .'\-]{2,50})""", RegexOption.IGNORE_CASE).find(bodyText)
            if (m != null) name = cleanCandidateName(m.groupValues[1])
        }
        return StudentProfile(name = name, roll = roll)
    }

    private fun extractStudentSilent(doc: Document, cookies: String): StudentProfile {
        val s1 = extractStudentFromDoc(doc)
        if (s1.name.isNotBlank() && s1.roll.isNotBlank()) return s1
        val indexDoc = fetchAuthenticatedDoc(PORTAL_HOME_URL, cookies) ?: return s1
        val s2 = extractStudentFromDoc(indexDoc)
        return StudentProfile(
            name = s1.name.ifBlank { s2.name },
            roll = s1.roll.ifBlank { s2.roll }
        )
    }

    // ---- JSON Parsers (WebView JS Bridge Fallback) ----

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
