package edu.amrita.allinone.model

import kotlin.math.ceil
import kotlin.math.max

data class AcademicTermOption(
    val id: String,
    val label: String,
    val selected: Boolean = false
)

enum class AttendanceStatus(val label: String) {
    SAFE("Safe"),
    WARNING("Warning"),
    DANGER("Danger")
}

data class AttendanceSubject(
    val serialNumber: String,
    val courseCode: String,
    val courseName: String,
    val className: String,
    val faculty: String,
    val total: Int,
    val present: Int,
    val dutyLeave: Int,
    val absent: Int,
    val medical: Int,
    val portalPercentage: Double
)

data class AbsentPeriodEntry(
    val date: String,
    val course: String,
    val period: String,
    val status: String, // "Absent" or "OD" (Approved OD overrides Absent)
    val odName: String = ""
)

data class AttendanceMetrics(
    val effectivePresent: Int,
    val effectiveTotal: Int,
    val percentage: Double,
    val status: AttendanceStatus,
    val canBunk: Int,
    val needToAttend: Int,
    val message: String
)

/**
 * Pure AttendEase-compatible attendance calculation.
 * - effectivePresent = present + dutyLeave + (if (includeMedical) medical else 0)
 * - canBunk: maximum consecutive classes skippable while staying >= minAttendancePercent
 * - needToAttend: minimum consecutive classes to attend to reach >= minAttendancePercent
 */
fun computeAttendanceMetrics(
    subject: AttendanceSubject,
    minAttendancePercent: Int = 75,
    includeMedical: Boolean = false,
    extraAttend: Int = 0,
    extraBunk: Int = 0
): AttendanceMetrics {
    val minPct = minAttendancePercent.coerceIn(50, 99).toDouble()
    val effectivePresent = (subject.present + subject.dutyLeave + (if (includeMedical) subject.medical else 0) + extraAttend)
        .coerceAtLeast(0)
    val effectiveTotal = (subject.total + extraAttend + extraBunk).coerceAtLeast(0)

    if (effectiveTotal <= 0) {
        return AttendanceMetrics(
            effectivePresent = 0,
            effectiveTotal = 0,
            percentage = 0.0,
            status = AttendanceStatus.SAFE,
            canBunk = 0,
            needToAttend = 0,
            message = "No classes recorded"
        )
    }

    val clampedPresent = effectivePresent.coerceAtMost(effectiveTotal)
    val percentage = (clampedPresent.toDouble() / effectiveTotal.toDouble()) * 100.0

    val status = when {
        percentage >= minPct + 5.0 -> AttendanceStatus.SAFE
        percentage >= minPct -> AttendanceStatus.WARNING
        else -> AttendanceStatus.DANGER
    }

    if (percentage >= minPct) {
        var canBunk = 0
        var testTotal = effectiveTotal
        while (canBunk < 1000) {
            testTotal++
            val nextPct = (clampedPresent.toDouble() / testTotal.toDouble()) * 100.0
            if (nextPct >= minPct) {
                canBunk++
            } else {
                break
            }
        }
        val msg = if (canBunk > 0) {
            val noun = if (canBunk == 1) "class" else "classes"
            "Can bunk $canBunk more $noun and stay \u2265${minAttendancePercent}%"
        } else {
            "On the edge \u2014 cannot bunk any more classes"
        }
        return AttendanceMetrics(
            effectivePresent = clampedPresent,
            effectiveTotal = effectiveTotal,
            percentage = percentage,
            status = status,
            canBunk = canBunk,
            needToAttend = 0,
            message = msg
        )
    } else {
        val ratio = minPct / 100.0
        val mathNeed = ceil((ratio * effectiveTotal - clampedPresent) / (1.0 - ratio)).toInt()
        var iterNeed = 0
        var futureTotal = effectiveTotal
        var futurePresent = clampedPresent
        while ((futurePresent.toDouble() / futureTotal.toDouble()) * 100.0 < minPct && iterNeed < 1000) {
            futureTotal++
            futurePresent++
            iterNeed++
        }
        val needToAttend = max(max(iterNeed, mathNeed), 0)
        val noun = if (needToAttend == 1) "class" else "classes"
        return AttendanceMetrics(
            effectivePresent = clampedPresent,
            effectiveTotal = effectiveTotal,
            percentage = percentage,
            status = status,
            canBunk = 0,
            needToAttend = needToAttend,
            message = "Attend $needToAttend consecutive $noun to reach ${minAttendancePercent}%"
        )
    }
}

/**
 * Exact integer check (adapted from ash0729/amrita-attendance AlertRules.java, MIT License):
 * Returns true if the student is currently >= [targetPercent]%, but missing 1 more class
 * will drop them strictly below [targetPercent]%.
 */
fun isOneAbsenceFromShortage(
    subject: AttendanceSubject,
    targetPercent: Int = 75,
    includeMedical: Boolean = false
): Boolean {
    val total = subject.total
    if (total <= 0) return false
    val effectivePresent = (subject.present + subject.dutyLeave + (if (includeMedical) subject.medical else 0))
        .coerceIn(0, total)
    val t = targetPercent.coerceIn(50, 99).toLong()
    return 100L * effectivePresent >= t * total && 100L * effectivePresent < t * (total + 1L)
}
