package com.tharunsaiputta.lockedin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.session.ConfirmationGate
import com.tharunsaiputta.lockedin.ui.control.ControlScreen
import com.tharunsaiputta.lockedin.ui.theme.LockedInTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject internal lateinit var games: GameControl

    @Inject internal lateinit var confirmations: ConfirmationGate

    @Inject internal lateinit var callLog: IncomingCallLog

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LockedInTheme {
                ControlScreen(games, confirmations, callLog)
            }
        }
    }
}
