package edu.amrita.allinone.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Amrita University Management System (AUMS) — Bengaluru Campus constants and models.
 * Record validation and parsers adapted from ash0729/amrita-attendance (MIT License).
 */
object AumsConfig {
    const val HOST = "aumsblr.amrita.edu"
    const val LOGIN_URL =
        "https://aumsblr.amrita.edu/cas/login?service=https%3A%2F%2Faumsblr.amrita.edu%2Faums%2FJsp%2FCore_Common%2Findex.jsp%3Ftask%3Doff"
    const val GRADES_PATH = "/aums/Jsp/StudentGrade/StudentPerformanceWithSurvey.jsp"
    const val MARKS_PATH = "/aums/Jsp/Marks/ViewPublishedMark.jsp"
    const val REGISTRATION_PATH = "/aums/Jsp/StudentCourseRegistration/RegisteredStudentsReports.jsp"
}

data class AumsCourseGrade(
    val code: String,
    val name: String,
    val term: String = "",
    val type: String = "",
    val grade: String = ""
)

data class AumsRegisteredCourse(
    val code: String,
    val name: String,
    val type: String = "",
    val category: String = "",
    val addToClass: String = "",
    val credits: String = ""
) {
    val creditsDouble: Double?
        get() = credits.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
}

data class AumsExamMarks(
    val name: String,
    val period: String = "",
    val type: String = "",
    val marks: Map<String, String> = emptyMap()
)

data class AumsSemesterRecord(
    val semValue: String,
    val semLabel: String,
    val grades: List<AumsCourseGrade> = emptyList(),
    val sgpa: String? = null,
    val cgpa: String? = null,
    val registration: List<AumsRegisteredCourse> = emptyList(),
    val totalCredits: String? = null,
    val marksCourses: List<String> = emptyList(),
    val exams: List<AumsExamMarks> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    val semNumber: Int
        get() = semLabel.trim().toIntOrNull()
            ?: Regex("(\\d+)").find(semLabel)?.groupValues?.get(1)?.toIntOrNull()
            ?: semValue.toIntOrNull()
            ?: 0

    val computedTotalCredits: Double
        get() {
            val explicit = totalCredits?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            if (explicit != null) return explicit
            return registration.sumOf { it.creditsDouble ?: 0.0 }
        }
}

data class AumsSnapshot(
    val semesters: Map<String, AumsSemesterRecord> = emptyMap(),
    val currentCgpa: String? = null,
    val lastSyncMs: Long = 0L
) {
    val isEmpty: Boolean
        get() = semesters.isEmpty()

    val sortedSemesters: List<AumsSemesterRecord>
        get() = semesters.values.sortedWith(
            compareByDescending<AumsSemesterRecord> { it.semNumber }
                .thenByDescending { it.semValue }
        )

    /** Extracts official course credits keyed by normalized course code across all synced semesters. */
    fun extractCourseCredits(): Map<String, Double> {
        val out = linkedMapOf<String, Double>()
        semesters.values.sortedBy { it.semNumber }.forEach { sem ->
            sem.registration.forEach { course ->
                val cr = course.creditsDouble
                val code = normalizeAumsCode(course.code)
                if (code.isNotEmpty() && cr != null) {
                    out[code] = cr
                }
            }
        }
        return out
    }

    /** Returns total registered credits across all semesters that also have a published SGPA. */
    fun totalCompletedGradedCredits(): Double {
        return semesters.values
            .filter { !it.sgpa.isNullOrBlank() && it.computedTotalCredits > 0.0 }
            .sumOf { it.computedTotalCredits }
    }

    /** Extracts official letter grades keyed by normalized course code across all synced semesters. */
    fun extractGradesByCourseCode(): Map<String, AmritaGrade> {
        val out = linkedMapOf<String, AmritaGrade>()
        semesters.values.sortedBy { it.semNumber }.forEach { sem ->
            sem.grades.forEach { g ->
                val code = normalizeAumsCode(g.code)
                val grade = AmritaGrade.fromNameOrLabel(g.grade)
                if (code.isNotEmpty() && grade != null) {
                    out[code] = grade
                }
            }
        }
        return out
    }

    /**
     * Computes (cgpa, completedCredits) from synced AUMS semesters, optionally excluding
     * semesters that overlap with [excludeCourseCodes] (e.g., an active term already being graded).
     * Works even when the AUMS header doesn't expose Current CGPA by computing the credit-weighted
     * average of published semester SGPAs (or graded course credits as fallback).
     */
    fun computeCgpaAndCredits(excludeCourseCodes: Set<String> = emptySet()): Pair<Double, Double>? {
        val creditsByCode = extractCourseCredits()
        var totalCredits = 0.0
        var totalWeighted = 0.0

        semesters.values.sortedBy { it.semNumber }.forEach { sem ->
            val semCodes = buildSet {
                sem.grades.forEach { add(normalizeAumsCode(it.code)) }
                sem.registration.forEach { add(normalizeAumsCode(it.code)) }
            }.filter { it.isNotEmpty() }.toSet()

            if (excludeCourseCodes.isNotEmpty() && semCodes.any { it in excludeCourseCodes }) {
                return@forEach
            }

            val publishedSgpa = sem.sgpa?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            val semCr = sem.computedTotalCredits

            if (publishedSgpa != null && semCr > 0.0) {
                totalCredits += semCr
                totalWeighted += publishedSgpa * semCr
            } else if (sem.grades.isNotEmpty()) {
                var gCr = 0.0
                var gWeighted = 0.0
                sem.grades.forEach { g ->
                    val grade = AmritaGrade.fromNameOrLabel(g.grade) ?: return@forEach
                    val code = normalizeAumsCode(g.code)
                    val cr = creditsByCode[code] ?: defaultCreditsForCourse(code, g.name)
                    if (cr > 0.0) {
                        gCr += cr
                        gWeighted += grade.points * cr
                    }
                }
                if (gCr > 0.0) {
                    totalCredits += gCr
                    totalWeighted += gWeighted
                }
            }
        }

        val officialCgpa = currentCgpa?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        if (totalCredits > 0.0) {
            val cgpa = if (excludeCourseCodes.isEmpty() && officialCgpa != null) {
                officialCgpa
            } else {
                totalWeighted / totalCredits
            }
            return cgpa to totalCredits
        }

        // Fallback: if we have official CGPA and registered credits across semesters, use them
        if (officialCgpa != null) {
            val allRegCredits = semesters.values.sumOf { it.computedTotalCredits }
            if (allRegCredits > 0.0) {
                return officialCgpa to allRegCredits
            }
        }
        return null
    }
}

private val AUMS_CODE_RE = Regex("^(?:\\d{2}[A-Z]{2,6}\\d{3,4}[A-Z]?|[A-Z]{2,6}\\d{3,4})$")
private val AUMS_GRADE_RE = Regex("^(?:[A-Z][+-]?|P|F|FA|AB|I|W|NP)$")
private val AUMS_NUM_RE = Regex("^\\d{1,3}(?:\\.\\d{1,2})?$")
private val AUMS_MARK_RE = Regex("^(?:\\d{1,3}(?:\\.\\d{1,2})?|NP)$")

fun normalizeAumsCode(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val cleaned = raw.trim()
        .uppercase(Locale.ROOT)
        .replace(Regex("[\\s\\u200B-\\u200D\\u2060\\uFEFF]+"), "")
        .replace(Regex("[*#†∗□]+$"), "")
    return if (AUMS_CODE_RE.matches(cleaned)) cleaned else ""
}

private fun cleanAumsText(raw: String?, maxLen: Int = 120): String {
    if (raw.isNullOrBlank()) return ""
    return raw.replace(Regex("\\s+"), " ").trim().take(maxLen)
}

/**
 * Merges a JSON payload returned by [aums-bridge.js] (either a JSON array of records or a single record object)
 * into [existing], returning the updated [AumsSnapshot] and count of merged record updates.
 */
fun mergeAumsRecordsPayload(
    existing: AumsSnapshot,
    payloadJson: String,
    nowMs: Long = System.currentTimeMillis()
): Pair<AumsSnapshot, Int> {
    val items = mutableListOf<JSONObject>()
    val trimmed = payloadJson.trim()
    if (trimmed.isEmpty()) return existing to 0
    try {
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { items.add(it) }
            }
        } else if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val recordsArr = obj.optJSONArray("records")
            if (recordsArr != null) {
                for (i in 0 until recordsArr.length()) {
                    recordsArr.optJSONObject(i)?.let { items.add(it) }
                }
            } else {
                items.add(obj)
            }
        }
    } catch (_: Exception) {
        return existing to 0
    }

    if (items.isEmpty()) return existing to 0

    val updated = existing.semesters.toMutableMap()
    var latestCgpa = existing.currentCgpa
    var mergedCount = 0

    for (rec in items) {
        val kind = rec.optString("kind").trim().lowercase(Locale.ROOT)
        val semValue = rec.optString("semValue").trim()
        val semLabel = cleanAumsText(rec.optString("semLabel"), 16)
        val data = rec.optJSONObject("data") ?: continue
        if (semValue.isEmpty() || semLabel.isEmpty()) continue

        val key = semLabel.ifBlank { semValue }
        val prev = updated[key] ?: AumsSemesterRecord(
            semValue = semValue,
            semLabel = semLabel
        )

        when (kind) {
            "grades" -> {
                val coursesArr = data.optJSONArray("courses")
                val gradesList = mutableListOf<AumsCourseGrade>()
                if (coursesArr != null) {
                    for (i in 0 until coursesArr.length()) {
                        val c = coursesArr.optJSONObject(i) ?: continue
                        val code = normalizeAumsCode(c.optString("code"))
                        if (code.isEmpty()) continue
                        val rawGrade = c.optString("grade").trim().uppercase(Locale.ROOT)
                        gradesList.add(
                            AumsCourseGrade(
                                code = code,
                                name = cleanAumsText(c.optString("name")),
                                term = cleanAumsText(c.optString("term"), 60),
                                type = cleanAumsText(c.optString("type"), 40),
                                grade = if (AUMS_GRADE_RE.matches(rawGrade)) rawGrade else ""
                            )
                        )
                    }
                }
                val sgpa = data.optString("sgpa").trim().takeIf { AUMS_NUM_RE.matches(it) }
                val cgpa = data.optString("cgpa").trim().takeIf {
                    AUMS_NUM_RE.matches(it) && (it.toDoubleOrNull() ?: 0.0) > 0.0
                }
                if (cgpa != null) latestCgpa = cgpa
                if (gradesList.isNotEmpty() || sgpa != null) {
                    updated[key] = prev.copy(
                        semValue = semValue,
                        semLabel = semLabel,
                        grades = gradesList.ifEmpty { prev.grades },
                        sgpa = sgpa ?: prev.sgpa,
                        cgpa = cgpa ?: prev.cgpa,
                        updatedAtMs = nowMs
                    )
                    mergedCount++
                }
            }

            "registration" -> {
                val coursesArr = data.optJSONArray("courses")
                val regList = mutableListOf<AumsRegisteredCourse>()
                if (coursesArr != null) {
                    for (i in 0 until coursesArr.length()) {
                        val c = coursesArr.optJSONObject(i) ?: continue
                        val code = normalizeAumsCode(c.optString("code"))
                        if (code.isEmpty()) continue
                        val cr = c.optString("credits").trim().takeIf { AUMS_NUM_RE.matches(it) } ?: ""
                        regList.add(
                            AumsRegisteredCourse(
                                code = code,
                                name = cleanAumsText(c.optString("name")),
                                type = cleanAumsText(c.optString("type"), 40),
                                category = cleanAumsText(c.optString("category"), 40),
                                addToClass = cleanAumsText(c.optString("addToClass"), 20),
                                credits = cr
                            )
                        )
                    }
                }
                val totalCredits = data.optString("totalCredits").trim().takeIf { AUMS_NUM_RE.matches(it) }
                if (regList.isNotEmpty()) {
                    updated[key] = prev.copy(
                        semValue = semValue,
                        semLabel = semLabel,
                        registration = regList,
                        totalCredits = totalCredits ?: prev.totalCredits,
                        updatedAtMs = nowMs
                    )
                    mergedCount++
                }
            }

            "marks" -> {
                val coursesArr = data.optJSONArray("courses")
                val codes = mutableListOf<String>()
                if (coursesArr != null) {
                    for (i in 0 until coursesArr.length()) {
                        val code = normalizeAumsCode(coursesArr.optString(i))
                        if (code.isNotEmpty()) codes.add(code)
                    }
                }
                val examsArr = data.optJSONArray("exams")
                val examsList = mutableListOf<AumsExamMarks>()
                if (examsArr != null) {
                    for (i in 0 until examsArr.length()) {
                        val e = examsArr.optJSONObject(i) ?: continue
                        val examName = cleanAumsText(e.optString("name"))
                        if (examName.isEmpty()) continue
                        val marksObj = e.optJSONObject("marks")
                        val marksMap = linkedMapOf<String, String>()
                        if (marksObj != null) {
                            val keys = marksObj.keys()
                            while (keys.hasNext()) {
                                val k = normalizeAumsCode(keys.next())
                                val v = marksObj.optString(k).trim().uppercase(Locale.ROOT)
                                if (k.isNotEmpty() && AUMS_MARK_RE.matches(v)) {
                                    marksMap[k] = v
                                }
                            }
                        }
                        examsList.add(
                            AumsExamMarks(
                                name = examName,
                                period = cleanAumsText(e.optString("period"), 40),
                                type = cleanAumsText(e.optString("type"), 40),
                                marks = marksMap
                            )
                        )
                    }
                }
                if (examsList.isNotEmpty()) {
                    updated[key] = prev.copy(
                        semValue = semValue,
                        semLabel = semLabel,
                        marksCourses = codes.ifEmpty { prev.marksCourses },
                        exams = examsList,
                        updatedAtMs = nowMs
                    )
                    mergedCount++
                }
            }
        }
    }

    val snapshot = AumsSnapshot(
        semesters = updated,
        currentCgpa = latestCgpa,
        lastSyncMs = if (mergedCount > 0) nowMs else existing.lastSyncMs
    )
    return snapshot to mergedCount
}

fun encodeAumsSnapshot(snapshot: AumsSnapshot): String {
    val root = JSONObject()
    root.put("currentCgpa", snapshot.currentCgpa ?: JSONObject.NULL)
    root.put("lastSyncMs", snapshot.lastSyncMs)
    val semObj = JSONObject()
    snapshot.semesters.forEach { (key, sem) ->
        val s = JSONObject()
        s.put("semValue", sem.semValue)
        s.put("semLabel", sem.semLabel)
        s.put("sgpa", sem.sgpa ?: JSONObject.NULL)
        s.put("cgpa", sem.cgpa ?: JSONObject.NULL)
        s.put("totalCredits", sem.totalCredits ?: JSONObject.NULL)
        s.put("updatedAtMs", sem.updatedAtMs)

        val gradesArr = JSONArray()
        sem.grades.forEach { g ->
            gradesArr.put(JSONObject().apply {
                put("code", g.code)
                put("name", g.name)
                put("term", g.term)
                put("type", g.type)
                put("grade", g.grade)
            })
        }
        s.put("grades", gradesArr)

        val regArr = JSONArray()
        sem.registration.forEach { r ->
            regArr.put(JSONObject().apply {
                put("code", r.code)
                put("name", r.name)
                put("type", r.type)
                put("category", r.category)
                put("addToClass", r.addToClass)
                put("credits", r.credits)
            })
        }
        s.put("registration", regArr)

        val marksCoursesArr = JSONArray()
        sem.marksCourses.forEach { marksCoursesArr.put(it) }
        s.put("marksCourses", marksCoursesArr)

        val examsArr = JSONArray()
        sem.exams.forEach { ex ->
            val mObj = JSONObject()
            ex.marks.forEach { (k, v) -> mObj.put(k, v) }
            examsArr.put(JSONObject().apply {
                put("name", ex.name)
                put("period", ex.period)
                put("type", ex.type)
                put("marks", mObj)
            })
        }
        s.put("exams", examsArr)

        semObj.put(key, s)
    }
    root.put("semesters", semObj)
    return root.toString()
}

fun decodeAumsSnapshot(rawJson: String?): AumsSnapshot {
    if (rawJson.isNullOrBlank()) return AumsSnapshot()
    return try {
        val root = JSONObject(rawJson)
        val currentCgpa = root.optString("currentCgpa", "").takeIf { it.isNotBlank() && it != "null" }
        val lastSyncMs = root.optLong("lastSyncMs", 0L)
        val semObj = root.optJSONObject("semesters") ?: return AumsSnapshot(currentCgpa = currentCgpa, lastSyncMs = lastSyncMs)
        val map = linkedMapOf<String, AumsSemesterRecord>()
        val keys = semObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val s = semObj.optJSONObject(key) ?: continue
            val grades = mutableListOf<AumsCourseGrade>()
            s.optJSONArray("grades")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val g = arr.optJSONObject(i) ?: continue
                    grades.add(
                        AumsCourseGrade(
                            code = g.optString("code"),
                            name = g.optString("name"),
                            term = g.optString("term"),
                            type = g.optString("type"),
                            grade = g.optString("grade")
                        )
                    )
                }
            }
            val registration = mutableListOf<AumsRegisteredCourse>()
            s.optJSONArray("registration")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    registration.add(
                        AumsRegisteredCourse(
                            code = r.optString("code"),
                            name = r.optString("name"),
                            type = r.optString("type"),
                            category = r.optString("category"),
                            addToClass = r.optString("addToClass"),
                            credits = r.optString("credits")
                        )
                    )
                }
            }
            val marksCourses = mutableListOf<String>()
            s.optJSONArray("marksCourses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { marksCourses.add(it) }
                }
            }
            val exams = mutableListOf<AumsExamMarks>()
            s.optJSONArray("exams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val mMap = linkedMapOf<String, String>()
                    e.optJSONObject("marks")?.let { mObj ->
                        val mk = mObj.keys()
                        while (mk.hasNext()) {
                            val code = mk.next()
                            mMap[code] = mObj.optString(code)
                        }
                    }
                    exams.add(
                        AumsExamMarks(
                            name = e.optString("name"),
                            period = e.optString("period"),
                            type = e.optString("type"),
                            marks = mMap
                        )
                    )
                }
            }
            map[key] = AumsSemesterRecord(
                semValue = s.optString("semValue", key),
                semLabel = s.optString("semLabel", key),
                grades = grades,
                sgpa = s.optString("sgpa", "").takeIf { it.isNotBlank() && it != "null" },
                cgpa = s.optString("cgpa", "").takeIf { it.isNotBlank() && it != "null" },
                registration = registration,
                totalCredits = s.optString("totalCredits", "").takeIf { it.isNotBlank() && it != "null" },
                marksCourses = marksCourses,
                exams = exams,
                updatedAtMs = s.optLong("updatedAtMs", 0L)
            )
        }
        AumsSnapshot(semesters = map, currentCgpa = currentCgpa, lastSyncMs = lastSyncMs)
    } catch (_: Exception) {
        AumsSnapshot()
    }
}
