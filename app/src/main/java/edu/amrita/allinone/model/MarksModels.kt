package edu.amrita.allinone.model

import java.net.URLEncoder
import java.util.Locale

enum class MarksTier(val label: String, val rangeLabel: String) {
    EXCELLENT("Excellent", "\u2265 90%"),
    GOOD("Good", "75\u201389%"),
    AVERAGE("Average", "60\u201374%"),
    NEEDS_ATTENTION("Low", "< 60%");

    companion object {
        fun fromPercentage(percentage: Double): MarksTier = when {
            percentage >= 90.0 -> EXCELLENT
            percentage >= 75.0 -> GOOD
            percentage >= 60.0 -> AVERAGE
            else -> NEEDS_ATTENTION
        }
    }
}

data class RawMarkRow(
    val rowIndex: Int,
    val courseName: String,
    val courseCode: String,
    val portalMarks: Double,
    val portalMax: Double,
    val component: String,
    val examName: String
)

data class MarkAssessment(
    val rowIndex: Int,
    val courseName: String,
    val courseCode: String,
    val portalMarks: Double,
    val portalMax: Double,
    val component: String,
    val examName: String,
    val baseMarksObtained: Double,
    val baseMaxMarks: Double,
    val targetMaxMarks: Double,
    val midsemAutoConverted: Boolean,
    val storageKey: String
) {
    val scaledObtained: Double
        get() = if (baseMaxMarks > 0.0) (baseMarksObtained / baseMaxMarks) * targetMaxMarks else 0.0

    val isCustomized: Boolean
        get() = kotlin.math.abs(targetMaxMarks - baseMaxMarks) > 0.001
}

data class CourseMarksGroup(
    val courseCode: String,
    val courseName: String,
    val assessments: List<MarkAssessment>
) {
    val totalObtained: Double get() = assessments.sumOf { it.scaledObtained }
    val totalMax: Double get() = assessments.sumOf { it.targetMaxMarks }
    val percentage: Double get() = if (totalMax > 0.0) (totalObtained / totalMax) * 100.0 else 0.0
    val tier: MarksTier get() = MarksTier.fromPercentage(percentage)
    val hasCustomMax: Boolean get() = assessments.any { it.isCustomized }
}

/**
 * Mirrors Amrita Marksheet Aggregator v2.3:
 * - Auto-converts non-ADM Midsem assessments scored out of 50 -> out of 20.
 * - Applies persisted per-assessment "Count Out Of" overrides.
 * - Groups assessments by courseCode sorted alphabetically.
 */
fun buildCourseMarksGroups(
    rows: List<RawMarkRow>,
    academicTerm: String,
    customMaxLookup: (storageKey: String) -> Double?
): List<CourseMarksGroup> {
    val term = academicTerm.ifBlank { "default" }
    val grouped = linkedMapOf<String, Pair<String, MutableList<MarkAssessment>>>()

    rows.forEach { row ->
        val isADM = row.courseCode.uppercase(Locale.ROOT).contains("ADM")
        val isMidsem = row.examName.lowercase(Locale.ROOT).contains("mid") ||
            row.component.lowercase(Locale.ROOT).contains("mid")
        val autoConvert = isMidsem && row.portalMax == 50.0 && !isADM

        val baseObtained = if (autoConvert) (row.portalMarks / 50.0) * 20.0 else row.portalMarks
        val baseMax = if (autoConvert) 20.0 else row.portalMax

        val encodedCode = try {
            URLEncoder.encode(row.courseCode, "UTF-8")
        } catch (_: Exception) {
            row.courseCode
        }
        val storageKey = "mark_agg_max_v23_${term}_${encodedCode}_${row.rowIndex}"
        val savedTarget = customMaxLookup(storageKey)?.takeIf { it.isFinite() && it > 0.0 }
        val targetMax = savedTarget ?: baseMax

        val assessment = MarkAssessment(
            rowIndex = row.rowIndex,
            courseName = row.courseName,
            courseCode = row.courseCode,
            portalMarks = row.portalMarks,
            portalMax = row.portalMax,
            component = row.component,
            examName = row.examName,
            baseMarksObtained = baseObtained,
            baseMaxMarks = baseMax,
            targetMaxMarks = targetMax,
            midsemAutoConverted = autoConvert,
            storageKey = storageKey
        )

        val entry = grouped.getOrPut(row.courseCode) { row.courseName to mutableListOf() }
        entry.second.add(assessment)
    }

    return grouped.entries
        .sortedBy { it.key }
        .map { (code, pair) ->
            CourseMarksGroup(
                courseCode = code,
                courseName = pair.first,
                assessments = pair.second
            )
        }
}

fun formatMarksNumber(value: Double): String {
    val rounded = kotlin.math.round(value)
    return if (kotlin.math.abs(value - rounded) < 0.005) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
