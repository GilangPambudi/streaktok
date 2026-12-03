package dev.pambudi.streaktok

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.ui.AppRoot
import dev.pambudi.streaktok.ui.theme.StreakTokTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppStore.init(this)
        setContent {
            val settings by AppStore.settings.collectAsStateWithLifecycle()
            StreakTokTheme(settings.themeColor) {
                AppRoot()
            }
        }
    }
}
