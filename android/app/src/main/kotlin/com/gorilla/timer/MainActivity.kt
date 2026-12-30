package com.gorilla.timer

import androidx.activity.SystemBarStyle
import android.graphics.Color
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.gorilla.timer.ui.GorillaTimerApp
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    /** The PDF another app has just handed over, until the import screen takes it. */
    private val sharedPdf = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, whatever the phone's theme: light icons in the system bars.
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        // Not when the screen is rebuilt: the same PDF would be imported a second time.
        if (savedInstanceState == null) sharedPdf.value = pdfOf(intent)
        val app = application as GorillaApp
        setContent { GorillaTimerApp(app.storage, app.weeks, app.log, app.backups, app.health, sharedPdf) }
        askForNotifications()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pdfOf(intent)?.let { sharedPdf.value = it }
    }

    private fun pdfOf(intent: Intent): Uri? {
        // Coming back from the recent apps replays the first intent, whose access to the file is over.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        // Another app must not make this one read its own private files.
        return uri?.takeIf { it.scheme == "content" }
    }

    /** The "timer running" notification needs this permission on Android 13+. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
