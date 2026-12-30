package com.gorilla.timer

import com.gorilla.timer.ui.backdrop
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gorilla.timer.ui.GorillaTheme
import com.gorilla.timer.ui.Ink
import com.gorilla.timer.ui.ScreenBar

/** What the app does with health data. Android opens it from the Health Connect permission screen, and requires it. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        setContent {
            GorillaTheme {
                Column(Modifier.fillMaxSize().backdrop()) {
                    ScreenBar("Health Connect", onBack = ::finish)
                    Text(
                        "Gorilla Training writes your finished sessions to Health Connect: their time, exercises, sets, reps, loads and effort.\n\n" +
                            "It only reads back its own sessions, to check them, and sends nothing to a server. You can turn this off in the app's settings, " +
                            "and delete the sessions in Health Connect.",
                        style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}
