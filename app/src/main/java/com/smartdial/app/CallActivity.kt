package com.smartdial.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smartdial.app.domain.model.CallPhase
import com.smartdial.app.telecom.CallManager
import com.smartdial.app.ui.screens.CallScreen
import com.smartdial.app.ui.theme.SmartDialTheme

/**
 * Dedicated full-screen Telecom call activity launched by [com.smartdial.app.telecom.SmartDialInCallService].
 * Displays over lock screen with edge-to-edge layout.
 */
class CallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val prefsRepo = (application as SmartDialApp).preferencesRepository

        setContent {
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.smartdial.app.domain.model.UserPreferences()
            )
            val callState by CallManager.activeCall.collectAsStateWithLifecycle()

            LaunchedEffect(callState.phase) {
                if (callState.phase == CallPhase.IDLE) {
                    finish()
                }
            }

            SmartDialTheme(themeStyle = prefs.themeStyle) {
                CallScreen(
                    state = callState,
                    buttonLayout = prefs.buttonLayout,
                    trayBlurMode = prefs.trayBlurMode
                )
            }
        }
    }
}
