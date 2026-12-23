package com.tharunsaiputta.lockedin

import android.app.Application
import com.tharunsaiputta.lockedin.di.AppScope
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class LockedInApplication : Application() {
    @Inject internal lateinit var sessions: GameSessionRepository

    @Inject @AppScope internal lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Android can start this process for a function call or for the screen. Both need the saved game.
        scope.launch { sessions.load() }
    }
}
