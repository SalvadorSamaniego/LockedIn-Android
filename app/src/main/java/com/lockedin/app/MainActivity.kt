package com.lockedin.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.lockedin.app.db.Db
import com.lockedin.app.templates.ConfigErrorScreen
import com.lockedin.app.templates.RootScreen
import com.lockedin.app.templates.theme.LockedInTheme

class MainActivity : ComponentActivity() {
    /** Reto abierto desde un enlace lockedin://reto/{id}. */
    private val pendingChallenge = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App clara: íconos oscuros en las barras del sistema, aunque el teléfono esté en modo oscuro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        handleLink(intent)
        setContent {
            LockedInTheme {
                val configError = Db.configError
                if (configError != null) {
                    ConfigErrorScreen(configError)
                } else {
                    RootScreen(
                        pendingChallengeId = pendingChallenge.value,
                        onChallengeOpened = { pendingChallenge.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "lockedin" && data.host == "reto") {
            data.pathSegments.firstOrNull()?.let { pendingChallenge.value = it }
        }
    }
}
