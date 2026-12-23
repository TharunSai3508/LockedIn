package com.tharunsaiputta.lockedin.di

import android.content.Context
import androidx.appfunctions.AppFunctionManager
import com.tharunsaiputta.lockedin.agent.DefaultAgentLabelProvider
import com.tharunsaiputta.lockedin.appfunctions.AppFunctionManagerSource
import com.tharunsaiputta.lockedin.appfunctions.SystemFunctionSwitch
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import com.tharunsaiputta.lockedin.session.FunctionSwitch
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.RunHistory
import com.tharunsaiputta.lockedin.session.SessionCallLog
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** A scope that lives as long as the app's process. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
interface AppModule {
    @Binds fun gameControl(impl: GameSessionRepository): GameControl

    @Binds fun incomingCallLog(impl: SessionCallLog): IncomingCallLog

    @Binds fun runExporter(impl: RunHistory): RunExporter

    @Binds fun agentLabelProvider(impl: DefaultAgentLabelProvider): AgentLabelProvider

    /** Nothing in this build provides one. An extension can, without a clash with the default label. */
    @BindsOptionalOf fun agentLabelSource(): AgentLabelSource

    @Binds fun functionSwitch(impl: SystemFunctionSwitch): FunctionSwitch

    /** Empty in this build. An extension adds to it. */
    @Multibinds fun homeExtras(): Set<@JvmSuppressWildcards HomeExtra>

    companion object {
        @Provides
        @Singleton
        @AppScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides
        fun timeSource(): TimeSource.WithComparableMarks = TimeSource.Monotonic
    }
}

/** Separate, so that tests can swap it. */
@Module
@InstallIn(SingletonComponent::class)
object AppFunctionManagerModule {
    @Provides
    fun source(@ApplicationContext context: Context) =
        AppFunctionManagerSource { AppFunctionManager.getInstance(context) }
}
