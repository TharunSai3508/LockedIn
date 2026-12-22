package com.tharunsaiputta.lockedin.ping

import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.tharunsaiputta.lockedin.game.GameInfo
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Temporary M0 check that AppFunctions and Hilt injection work end to end.
 *
 * Delete it before adding game functions in M3: the app may have only one AppFunction service.
 */
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "PingAppFunctionService",
    appFunctionXmlFileName = "ping_app_function_service",
)
abstract class BasePingAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var responder: PingResponder

    /**
     * Checks that the game is reachable.
     *
     * @return A short greeting from the game.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun ping(): String = withContext(Dispatchers.Default) { responder.reply() }
}

/** Injected so that a successful ping also proves Hilt works in the generated service. */
class PingResponder @Inject constructor() {
    fun reply(): String = "pong from ${GameInfo.TITLE}"
}
