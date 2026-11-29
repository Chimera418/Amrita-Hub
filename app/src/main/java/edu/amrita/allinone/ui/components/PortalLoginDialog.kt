package edu.amrita.allinone.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import edu.amrita.allinone.engine.PortalBrowserActivity

/** Launches the real GeckoView portal browser for Microsoft SSO/MFA. */
@Composable
fun PortalLoginDialog(onDismiss: () -> Unit, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) onSignedIn()
        else onDismiss()
    }

    LaunchedEffect(Unit) {
        launcher.launch(
            Intent(context, PortalBrowserActivity::class.java)
                .putExtra(PortalBrowserActivity.EXTRA_MODE, "login")
                .putExtra(PortalBrowserActivity.EXTRA_URL, "https://students.amrita.edu/client/index")
        )
    }
}
