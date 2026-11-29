package edu.amrita.allinone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import edu.amrita.feedbackautomater.ui.MainViewModel
import edu.amrita.feedbackautomater.ui.screens.ActivityLogScreen
import edu.amrita.feedbackautomater.ui.screens.MultiStudentScreen
import edu.amrita.feedbackautomater.ui.screens.SingleRunScreen

/**
 * Hosts the junctioned Feedback Automater screens (Single / Queue / Logs)
 * controlled by the contextual bottom navigation bar in AllInOneActivity.
 */
@Composable
fun FeedbackHostScreen(
    vm: MainViewModel,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by vm.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current

    state.completionSummary?.let { summary ->
        LaunchedEffect(summary) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        AlertDialog(
            onDismissRequest = { vm.dismissCompletionSummary() },
            title = { Text(summary.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary.subtitle)
                    Text("Done: ${summary.doneCount}")
                    Text("Already done: ${summary.skippedCount}")
                    Text("Failed: ${summary.failedCount}")
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.dismissCompletionSummary() }) { Text("Close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.dismissCompletionSummary()
                    onSubTabChange(2)
                }) { Text("View logs") }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (subTab) {
            0 -> SingleRunScreen(state, vm)
            1 -> MultiStudentScreen(state, vm)
            else -> ActivityLogScreen(state, vm)
        }
    }
}
