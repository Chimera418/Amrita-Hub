package edu.amrita.allinone.model

import edu.amrita.allinone.data.CourseCatalog
import java.util.Locale

/**
 * Amrita Vishwa Vidyapeetham (Bengaluru) 10-point relative grading scale.
 * Note: A+ carries 9.5 grade points per Amrita academic regulations.
 */
enum class AmritaGrade(
    val label: String,
    val points: Double,
    val description: String
) {
    O("O", 10.0, "Outstanding"),
    A_PLUS("A+", 9.5, "Excellent"),
    A("A", 9.0, "Very Good"),
    B_PLUS("B+", 8.0, "Good"),
    B("B", 7.0, "Above Average"),
    C("C", 6.0, "Average"),
    P("P", 5.0, "Pass"),
    F("F", 0.0, "Fail"),
    FA("FA", 0.0, "Attendance Fail"),
    I("I", 0.0, "Incomplete");

    companion object {
        fun fromNameOrLabel(raw: String?): AmritaGrade? {
            if (raw.isNullOrBlank()) return null
            val clean = raw.trim()
            return entries.firstOrNull {
                it.name.equals(clean, ignoreCase = true) || it.label.equals(clean, ignoreCase = true)
            }
        }
    }
}

data class CustomGpaCourse(
    val id: String,
    val termId: String,
    val courseCode: String,
    val courseName: String,
    val credits: Double = 3.0
)

data class GpaCourseEntry(
    val courseKey: String,
    val courseCode: String,
    val courseName: String,
    val credits: Double,
    val grade: AmritaGrade?,
    val isCustom: Boolean = false
)

data class GpaSummary(
    val sgpa: Double,
    val semesterCredits: Double,
    val gradedCourseCount: Int,
    val totalCourseCount: Int,
    val cgpa: Double,
    val cumulativeCredits: Double,
    val usesPreviousInputs: Boolean
)

// Only capture an optional 1-letter suffix (e.g. "25CSA501A Data...") when followed by whitespace/separator,
// so glued portal strings like "22AIE201Fundamentals of AI" never eat the first letter of the course name.
private val GLUED_COURSE_CODE_RE = Regex("^([0-9]{2}[A-Za-z]{2,5}[0-9]{3,4}(?:[A-Za-z](?=[\\s\\-:]))?)[\\s\\-:]*([A-Za-z].+)$")

/**
 * Splits glued portal course strings like "22AIE301Probabilistic Reasoning" into
 * ("22AIE301", "Probabilistic Reasoning") and avoids repeating identical code/name strings.
 */
fun splitCourseCodeAndName(rawCode: String, rawName: String): Pair<String, String> {
    val c = rawCode.trim()
    val n = rawName.trim()
    val source = when {
        c.isNotEmpty() && (n.isEmpty() || n.equals(c, ignoreCase = true)) -> c
        n.isNotEmpty() && c.isEmpty() -> n
        else -> {
            // Check if c itself accidentally holds glued code+name
            val m = GLUED_COURSE_CODE_RE.find(c)
            if (m != null && n.equals(c, ignoreCase = true)) {
                return m.groupValues[1].uppercase(Locale.ROOT) to m.groupValues[2].trim()
            }
            return c to n
        }
    }
    val m = GLUED_COURSE_CODE_RE.find(source)
    return if (m != null) {
        m.groupValues[1].uppercase(Locale.ROOT) to m.groupValues[2].trim()
    } else {
        "" to source
    }
}

fun gpaCourseKey(courseCode: String, courseName: String): String {
    val (cleanCode, cleanName) = splitCourseCodeAndName(courseCode, courseName)
    val code = cleanCode.trim().uppercase(Locale.ROOT)
    if (code.isNotEmpty()) return code
    return cleanName.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), "_")
}

fun defaultCreditsForCourse(courseCode: String, courseName: String): Double {
    val combined = "$courseCode $courseName".lowercase(Locale.ROOT)
    return when {
        "lab" in combined || "practical" in combined || "workshop" in combined -> 1.0
        "seminar" in combined || "cultural" in combined || "amrita values" in combined -> 2.0
        else -> 3.0
    }
}

fun buildGpaEntriesForTerm(
    attendanceSubjects: List<AttendanceSubject>,
    customCourses: List<CustomGpaCourse>,
    savedCredits: Map<String, Double>,
    savedGrades: Map<String, AmritaGrade>
): List<GpaCourseEntry> {
    val entries = linkedMapOf<String, GpaCourseEntry>()

    attendanceSubjects.forEach { subj ->
        val (cleanCode, cleanName) = splitCourseCodeAndName(subj.courseCode, subj.courseName)
        val key = gpaCourseKey(cleanCode, cleanName)
        val legacyKey = subj.courseCode.trim().uppercase(Locale.ROOT)
        if (key.isBlank() || entries.containsKey(key)) return@forEach
        val credits = savedCredits[key]
            ?: savedCredits[legacyKey]
            ?: defaultCreditsForCourse(cleanCode, cleanName)
        val grade = savedGrades[key] ?: savedGrades[legacyKey]
        entries[key] = GpaCourseEntry(
            courseKey = key,
            courseCode = cleanCode,
            courseName = CourseCatalog.resolveTitle(cleanCode, cleanName).ifBlank { cleanCode },
            credits = credits,
            grade = grade,
            isCustom = false
        )
    }

    customCourses.forEach { custom ->
        val key = custom.id
        val credits = savedCredits[key] ?: custom.credits
        entries[key] = GpaCourseEntry(
            courseKey = key,
            courseCode = custom.courseCode.trim(),
            courseName = custom.courseName.trim().ifBlank { custom.courseCode.trim() },
            credits = credits,
            grade = savedGrades[key],
            isCustom = true
        )
    }

    return entries.values.toList()
}

fun computeGpaSummary(
    currentEntries: List<GpaCourseEntry>,
    previousCgpa: Double?,
    previousCredits: Double?,
    allTermSummaries: List<Pair<Double, Double>> = emptyList()
): GpaSummary {
    var semCredits = 0.0
    var semWeighted = 0.0
    var gradedCount = 0

    currentEntries.forEach { entry ->
        if (entry.grade != null && entry.credits > 0.0) {
            semCredits += entry.credits
            semWeighted += entry.credits * entry.grade.points
            gradedCount++
        }
    }

    val sgpa = if (semCredits > 0.0) semWeighted / semCredits else 0.0

    val prevCgpa = previousCgpa?.takeIf { it.isFinite() && it in 0.0..10.0 }
    val prevCreds = previousCredits?.takeIf { it.isFinite() && it > 0.0 }

    val (cgpa, totalCreds, usesPrev) = if (prevCgpa != null && prevCreds != null) {
        val totalC = prevCreds + semCredits
        val totalW = (prevCgpa * prevCreds) + semWeighted
        Triple(if (totalC > 0.0) totalW / totalC else 0.0, totalC, true)
    } else if (allTermSummaries.isNotEmpty()) {
        val totalC = allTermSummaries.sumOf { it.first }
        val totalW = allTermSummaries.sumOf { it.second }
        Triple(if (totalC > 0.0) totalW / totalC else sgpa, totalC, false)
    } else {
        Triple(sgpa, semCredits, false)
    }

    return GpaSummary(
        sgpa = sgpa,
        semesterCredits = semCredits,
        gradedCourseCount = gradedCount,
        totalCourseCount = currentEntries.size,
        cgpa = cgpa,
        cumulativeCredits = totalCreds,
        usesPreviousInputs = usesPrev
    )
}

fun formatCredits(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

data class TargetCgpaPlan(
    val targetCgpa: Double,
    val requiredNextSemSgpa: Double,
    val reachableNextSem: Boolean,
    val remainingSemesters: Int,
    val requiredAvgRemainingSgpa: Double,
    val reachableAcrossRemaining: Boolean
)

/**
 * Reverse-solves the required SGPA to achieve [targetCgpa] given [currentCgpa] over [completedCredits],
 * both for the single upcoming semester ([nextSemCredits]) and averaged across [remainingSemesters].
 */
fun computeTargetCgpaPlan(
    currentCgpa: Double,
    completedCredits: Double,
    targetCgpa: Double,
    nextSemCredits: Double,
    remainingSemesters: Int
): TargetCgpaPlan? {
    if (!currentCgpa.isFinite() || currentCgpa !in 0.0..10.0) return null
    if (!targetCgpa.isFinite() || targetCgpa !in 0.0..10.0) return null
    if (!completedCredits.isFinite() || completedCredits < 0.0) return null
    if (!nextSemCredits.isFinite() || nextSemCredits <= 0.0) return null
    val remSems = remainingSemesters.coerceIn(1, 12)

    val currentWeighted = currentCgpa * completedCredits
    val nextTotalCredits = completedCredits + nextSemCredits
    val reqNext = ((targetCgpa * nextTotalCredits) - currentWeighted) / nextSemCredits

    val multiCredits = nextSemCredits * remSems
    val multiTotalCredits = completedCredits + multiCredits
    val reqAvg = ((targetCgpa * multiTotalCredits) - currentWeighted) / multiCredits

    return TargetCgpaPlan(
        targetCgpa = targetCgpa,
        requiredNextSemSgpa = reqNext,
        reachableNextSem = reqNext <= 10.0,
        remainingSemesters = remSems,
        requiredAvgRemainingSgpa = reqAvg,
        reachableAcrossRemaining = reqAvg <= 10.0
    )
}
