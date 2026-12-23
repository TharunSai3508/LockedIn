package com.tharunsaiputta.lockedin.di

import com.tharunsaiputta.lockedin.agent.DefaultAgentLabelProvider
import com.tharunsaiputta.lockedin.appfunctions.SystemFunctionSwitch
import com.tharunsaiputta.lockedin.core.agent.AgentLabelProvider
import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.run.RunExporter
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.session.FileRunExporter
import com.tharunsaiputta.lockedin.session.FunctionSwitch
import com.tharunsaiputta.lockedin.session.GameSessionRepository
import com.tharunsaiputta.lockedin.session.SessionCallLog
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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

    @Binds fun runExporter(impl: FileRunExporter): RunExporter

    @Binds fun agentLabelProvider(impl: DefaultAgentLabelProvider): AgentLabelProvider

    /** Nothing in this build provides one. An extension can, without a clash with the default label. */
    @BindsOptionalOf fun agentLabelSource(): AgentLabelSource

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
interface FunctionSwitchModule {
    @Binds fun functionSwitch(impl: SystemFunctionSwitch): FunctionSwitch
}
