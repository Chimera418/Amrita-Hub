package edu.amrita.allinone.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import edu.amrita.allinone.AllInOneActivity
import edu.amrita.allinone.data.AllInOnePrefs
import edu.amrita.allinone.engine.AmritaPortalEngine
import edu.amrita.allinone.model.AutoSyncInterval
import edu.amrita.allinone.model.SyncChangeEntry
import edu.amrita.allinone.model.computeAttendanceDiffs
import edu.amrita.allinone.model.computeNewMarkDiffs
import edu.amrita.allinone.model.formatMarksNumber
import edu.amrita.allinone.model.isOneAbsenceFromShortage
import edu.amrita.feedbackautomater.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object PortalSyncScheduler {
    private const val JOB_ID = 41801

    fun reschedule(context: Context, prefs: AllInOnePrefs) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val interval = AutoSyncInterval.fromKey(prefs.autoSyncIntervalKey)
        if (interval == AutoSyncInterval.OFF || interval.hours <= 0L) {
            scheduler.cancel(JOB_ID)
            return
        }

        val networkType = if (prefs.autoSyncWifiOnly) {
            JobInfo.NETWORK_TYPE_UNMETERED
        } else {
            JobInfo.NETWORK_TYPE_ANY
        }

        val component = ComponentName(context, PortalSyncJobService::class.java)
        val jobInfo = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(networkType)
            .setPeriodic(TimeUnit.HOURS.toMillis(interval.hours))
            .build()

        runCatching { scheduler.schedule(jobInfo) }
    }

    fun isWithinCollegeHours(now: Calendar = Calendar.getInstance()): Boolean {
        val day = now.get(Calendar.DAY_OF_WEEK)
        val isWeekday = day in Calendar.MONDAY..Calendar.FRIDAY
        val hour = now.get(Calendar.HOUR_OF_DAY)
        return isWeekday && hour in 8 until 18
    }
}

class PortalSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        if (params == null) return false
        val prefs = AllInOnePrefs(applicationContext)
        val interval = AutoSyncInterval.fromKey(prefs.autoSyncIntervalKey)
        if (interval == AutoSyncInterval.OFF) return false

        if (prefs.autoSyncCollegeHoursOnly && !PortalSyncScheduler.isWithinCollegeHours()) {
            return false
        }

        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                runSilentSync(prefs)
            } catch (_: Exception) {
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        activeJob = null
        return false
    }

    private suspend fun runSilentSync(prefs: AllInOnePrefs) {
        val engine = AmritaPortalEngine(applicationContext)
        val savedAttTerm = prefs.lastAttendanceTermId.ifBlank { null }
        val savedMarksTerm = prefs.lastMarksTermId.takeIf { it != "default" && it.isNotBlank() }

        val pair = engine.tryFetchBothSilent(savedAttTerm, savedMarksTerm) ?: return
        val (att, marks) = pair
        val now = System.currentTimeMillis()

        val prevAttByTerm = prefs.loadAttendanceByTerm().toMutableMap()
        val prevAttSubjects = prevAttByTerm[att.activeTermId] ?: prefs.loadAttendanceCache().first
        val attDiffs = computeAttendanceDiffs(
            previous = prevAttSubjects,
            updated = att.subjects,
            minAttendancePercent = prefs.minAttendancePercent,
            includeMedical = prefs.includeMedicalLeave
        )

        val prevMarksByTerm = prefs.loadMarksByTerm().toMutableMap()
        val prevMarkRows = prevMarksByTerm[marks.activeTermId] ?: prefs.loadMarksCache().first
        val markDiffs = computeNewMarkDiffs(previous = prevMarkRows, updated = marks.rows)

        prevAttByTerm.putAll(att.byTerm)
        if (att.activeTermId.isNotBlank()) prevAttByTerm[att.activeTermId] = att.subjects
        prefs.saveAttendanceCache(att.subjects, att.terms, prevAttByTerm)
        prefs.lastAttendanceSyncMs = now
        if (att.activeTermId.isNotBlank()) prefs.lastAttendanceTermId = att.activeTermId

        prevMarksByTerm.putAll(marks.byTerm)
        if (marks.activeTermId.isNotBlank()) prevMarksByTerm[marks.activeTermId] = marks.rows
        prefs.saveMarksCache(marks.rows, marks.terms, prevMarksByTerm)
        prefs.lastMarksSyncMs = now
        if (marks.activeTermId.isNotBlank()) prefs.lastMarksTermId = marks.activeTermId

        val mergedName = att.student.name.ifBlank { marks.student.name }
        val mergedRoll = att.student.roll.ifBlank { marks.student.roll }
        if (mergedName.isNotBlank()) prefs.studentName = mergedName
        if (mergedRoll.isNotBlank()) prefs.studentRoll = mergedRoll

        val changes = mutableListOf<SyncChangeEntry>()
        attDiffs.forEach { d ->
            val pctText = String.format(Locale.US, "%.1f%%", d.newPercent)
            val cat = if (d.droppedBelowTarget) "shortage" else "attendance"
            changes += SyncChangeEntry(
                timestampMs = now,
                category = cat,
                title = d.courseCode.ifBlank { d.courseName },
                detail = "${d.summaryBadge} ($pctText)"
            )
        }
        markDiffs.forEach { m ->
            changes += SyncChangeEntry(
                timestampMs = now,
                category = "marks",
                title = m.courseCode.ifBlank { m.courseName },
                detail = "${m.label}: ${formatMarksNumber(m.obtained)}/${formatMarksNumber(m.maxMarks)}"
            )
        }
        if (changes.isNotEmpty()) {
            prefs.appendSyncChangelog(changes)
        }

        val shortages = attDiffs.filter { it.droppedBelowTarget }
        if (prefs.notifyShortage && shortages.isNotEmpty()) {
            val line = shortages.joinToString(", ") {
                "${it.courseCode.ifBlank { it.courseName }} (${String.format(Locale.US, "%.1f%%", it.newPercent)})"
            }
            PortalSyncNotificationHelper.notify(
                context = applicationContext,
                id = 4101,
                title = "Attendance dropped below ${prefs.minAttendancePercent}%",
                body = line
            )
        }

        // "One Absence Away from Shortage" early warning (only for subjects that newly hit the brink)
        if (prefs.notifyShortage && att.subjects.isNotEmpty()) {
            val prevBrinkKeys = prevAttSubjects
                .filter { isOneAbsenceFromShortage(it, prefs.minAttendancePercent, prefs.includeMedicalLeave) }
                .map { it.courseCode.ifBlank { it.courseName }.uppercase(Locale.ROOT) }
                .toSet()
            val newlyOnBrink = att.subjects.filter { subj ->
                val key = subj.courseCode.ifBlank { subj.courseName }.uppercase(Locale.ROOT)
                key !in prevBrinkKeys && isOneAbsenceFromShortage(subj, prefs.minAttendancePercent, prefs.includeMedicalLeave)
            }
            if (newlyOnBrink.isNotEmpty()) {
                val line = newlyOnBrink.joinToString(", ") { s ->
                    val label = s.courseCode.ifBlank { s.courseName }
                    val eff = (s.present + s.dutyLeave + (if (prefs.includeMedicalLeave) s.medical else 0)).coerceIn(0, s.total)
                    val pct = if (s.total > 0) (eff * 100.0) / s.total else 0.0
                    "$label (${String.format(Locale.US, "%.1f%%", pct)})"
                }
                PortalSyncNotificationHelper.notify(
                    context = applicationContext,
                    id = 4104,
                    title = "1 absence away from ${prefs.minAttendancePercent}% shortage",
                    body = line
                )
            }
        }

        if (prefs.notifyNewMarks && markDiffs.isNotEmpty()) {
            val first = markDiffs.first()
            val body = if (markDiffs.size == 1) {
                "${first.courseName}: ${first.label} (${formatMarksNumber(first.obtained)}/${formatMarksNumber(first.maxMarks)})"
            } else {
                "${markDiffs.size} new mark entries posted (${first.courseCode.ifBlank { first.courseName }} & more)"
            }
            PortalSyncNotificationHelper.notify(
                context = applicationContext,
                id = 4102,
                title = "New marks published",
                body = body
            )
        }

        if (prefs.notifyAttendanceUpdates && attDiffs.isNotEmpty() && shortages.isEmpty()) {
            val first = attDiffs.first()
            val body = if (attDiffs.size == 1) {
                "${first.courseName}: ${first.summaryBadge} (${String.format(Locale.US, "%.1f%%", first.newPercent)})"
            } else {
                "${attDiffs.size} subjects updated (${first.courseCode.ifBlank { first.courseName }}: ${first.summaryBadge})"
            }
            PortalSyncNotificationHelper.notify(
                context = applicationContext,
                id = 4103,
                title = "Attendance updated",
                body = body
            )
        }
    }
}

object PortalSyncNotificationHelper {
    private const val CHANNEL_ID = "portal_sync_updates"

    fun notify(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Portal Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Optional alerts for attendance shortages and newly published marks"
        }
        nm.createNotificationChannel(channel)

        val tapIntent = Intent(context, AllInOneActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_art)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(id, notif) }
    }
}
