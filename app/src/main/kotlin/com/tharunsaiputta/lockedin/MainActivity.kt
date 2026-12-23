package com.tharunsaiputta.lockedin

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import com.tharunsaiputta.lockedin.ui.LockedInApp
import com.tharunsaiputta.lockedin.ui.theme.LockedInTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject internal lateinit var extras: Set<@JvmSuppressWildcards HomeExtra>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the icons in the system bars must always be light.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            LockedInTheme { LockedInApp(extras) }
        }
    }
}
