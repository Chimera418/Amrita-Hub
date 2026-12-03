package edu.amrita.allinone.model

import java.util.Locale

enum class AutoSyncInterval(
    val storageKey: String,
    val label: String,
    val hours: Long
) {
    OFF("off", "Off", 0L),
    EVERY_1H("1h", "Every 1 hour", 1L),
    EVERY_3H("3h", "Every 3 hours", 3L),
    EVERY_6H("6h", "Every 6 hours", 6L);

    companion object {
        fun fromKey(key: String?): AutoSyncInterval =
            entries.firstOrNull { it.storageKey == key } ?: OFF
    }
}

data class AttendanceCourseDiff(
    val courseKey: String,
    val courseCode: String,
    val courseName: String,
    val deltaPresent: Int,
    val deltaAbsent: Int,
    val deltaDutyLeave: Int,
    val deltaMedical: Int,
    val deltaTotal: Int,
    val newPercent: Double,
    val droppedBelowTarget: Boolean
) {
    val summaryBadge: String
        get() = buildList {
            if (deltaPresent > 0) add("+$deltaPresent Present")
            if (deltaAbsent > 0) add("+$deltaAbsent Absent")
            if (deltaDutyLeave > 0) add("+$deltaDutyLeave OD")
            if (deltaMedical > 0) add("+$deltaMedical ML")
            if (isEmpty() && deltaTotal != 0) add("${if (deltaTotal > 0) "+" else ""}$deltaTotal Total")
        }.joinToString(" • ")
}

data class NewMarkDiff(
    val courseCode: String,
    val courseName: String,
    val label: String,
    val obtained: Double,
    val maxMarks: Double
)

data class SyncChangeEntry(
    val timestampMs: Long,
    val category: String, // "attendance", "shortage", "marks"
    val title: String,
    val detail: String
)

fun computeAttendanceDiffs(
    previous: List<AttendanceSubject>,
    updated: List<AttendanceSubject>,
    minAttendancePercent: Int,
    includeMedical: Boolean
): List<AttendanceCourseDiff> {
    if (previous.isEmpty() || updated.isEmpty()) return emptyList()
    val prevByKey = previous.associateBy { gpaCourseKey(it.courseCode, it.courseName) }
    val diffs = mutableListOf<AttendanceCourseDiff>()

    for (curr in updated) {
        val (cleanCode, cleanName) = splitCourseCodeAndName(curr.courseCode, curr.courseName)
        val key = gpaCourseKey(cleanCode, cleanName)
        val old = prevByKey[key] ?: continue

        val dPresent = curr.present - old.present
        val dAbsent = curr.absent - old.absent
        val dOd = curr.dutyLeave - old.dutyLeave
        val dMl = curr.medical - old.medical
        val dTotal = curr.total - old.total

        if (dPresent == 0 && dAbsent == 0 && dOd == 0 && dMl == 0 && dTotal == 0) continue

        val oldMetrics = computeAttendanceMetrics(old, minAttendancePercent, includeMedical)
        val newMetrics = computeAttendanceMetrics(curr, minAttendancePercent, includeMedical)
        val dropped = oldMetrics.percentage >= minAttendancePercent && newMetrics.percentage < minAttendancePercent

        diffs += AttendanceCourseDiff(
            courseKey = key,
            courseCode = cleanCode,
            courseName = cleanName,
            deltaPresent = dPresent,
            deltaAbsent = dAbsent,
            deltaDutyLeave = dOd,
            deltaMedical = dMl,
            deltaTotal = dTotal,
            newPercent = newMetrics.percentage,
            droppedBelowTarget = dropped
        )
    }
    return diffs
}

fun computeNewMarkDiffs(
    previous: List<RawMarkRow>,
    updated: List<RawMarkRow>
): List<NewMarkDiff> {
    if (previous.isEmpty() || updated.isEmpty()) return emptyList()

    fun rowSignature(r: RawMarkRow): String =
        "${r.courseCode.trim().uppercase(Locale.ROOT)}|${r.component.trim().lowercase(Locale.ROOT)}|${r.examName.trim().lowercase(Locale.ROOT)}"

    val prevMap = previous.associateBy { rowSignature(it) }
    val diffs = mutableListOf<NewMarkDiff>()

    for (curr in updated) {
        val sig = rowSignature(curr)
        val old = prevMap[sig]
        val isNewOrChanged = old == null ||
            kotlin.math.abs(old.portalMarks - curr.portalMarks) > 1e-4 ||
            kotlin.math.abs(old.portalMax - curr.portalMax) > 1e-4
        if (!isNewOrChanged) continue

        val label = listOf(curr.component.trim(), curr.examName.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")
            .ifBlank { "Assessment" }

        diffs += NewMarkDiff(
            courseCode = curr.courseCode.trim(),
            courseName = curr.courseName.trim().ifBlank { curr.courseCode.trim() },
            label = label,
            obtained = curr.portalMarks,
            maxMarks = curr.portalMax
        )
    }
    return diffs
}
