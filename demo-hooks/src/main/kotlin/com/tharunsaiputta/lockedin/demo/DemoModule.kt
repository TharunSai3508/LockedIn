package com.tharunsaiputta.lockedin.demo

import com.tharunsaiputta.lockedin.core.agent.AgentLabelSource
import com.tharunsaiputta.lockedin.core.game.GameControl
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.ui.HomeExtra
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Module
@InstallIn(SingletonComponent::class)
interface DemoModule {
    @Binds fun agentLabelSource(impl: BridgeAgentLabelProvider): AgentLabelSource

    @Binds @IntoSet fun connectExtra(impl: ConnectExtra): HomeExtra
}

/** What the receiver and the provider need. A provider can exist before the app has started, so both ask late. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface DemoEntryPoint {
    fun commands(): BridgeCommands

    fun gameControl(): GameControl

    fun ownFunctions(): OwnFunctions

    fun connection(): ConnectionStatus
}

/** Waits a moment for the saved game, in case Android has only just started the app. Null if there is no game. */
internal suspend fun GameControl.loadedStatus(): GameStatus? =
    withTimeoutOrNull(3.seconds) { status.first { it != null } }
