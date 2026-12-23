package com.tharunsaiputta.lockedin.appfunctions

import androidx.appfunctions.AppFunctionData
import androidx.appfunctions.AppFunctionException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionName
import androidx.appfunctions.AppFunctionSearchSpec
import androidx.appfunctions.ExecuteAppFunctionRequest
import androidx.appfunctions.ExecuteAppFunctionResponse
import androidx.appfunctions.metadata.AppFunctionMetadata
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.game.escape.solve.Move
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** Finds and calls the app's functions the way an assistant does. */
class FunctionCaller(private val manager: AppFunctionManager, private val packageName: String) {

    suspend fun functions(): List<AppFunctionMetadata> =
        manager.searchAppFunctions(AppFunctionSearchSpec(packageNames = setOf(packageName)))

    suspend fun enabledActions(): Set<EscapeAction> {
        val names = EscapeAction.entries.map { AppFunctionName(packageName, it.functionId) }
        val states = manager.getAppFunctionStates(names).associate { it.functionName.functionIdentifier to it.isEnabled }
        return EscapeAction.entries.filter { states.getValue(it.functionId) }.toSet()
    }

    /** Calls a function with its arguments in declaration order. */
    suspend fun execute(action: EscapeAction, vararg arguments: String): ExecuteAppFunctionResponse {
        val function = functions().single { it.id == action.functionId }
        val parameters = AppFunctionData.Builder(function.parameters, function.packageMetadata.components)
        check(function.parameters.size == arguments.size) { "Wrong number of arguments for ${action.functionName}" }
        function.parameters.zip(arguments).forEach { (parameter, value) -> parameters.setString(parameter.name, value) }
        return manager.executeAppFunction(ExecuteAppFunctionRequest(packageName, function.id, parameters.build()))
    }

    /** Calls a function that must work, and returns its result. */
    suspend fun call(action: EscapeAction, vararg arguments: String): AppFunctionData =
        assertNotNull(success(action, *arguments).getAppFunctionData(RESULT))

    suspend fun play(move: Move): AppFunctionData = call(move.action, *move.arguments.toTypedArray())

    /** Like [call], for a function that returns a list. */
    suspend fun callForList(action: EscapeAction, vararg arguments: String): List<AppFunctionData> =
        success(action, *arguments).getAppFunctionDataList(RESULT).orEmpty()

    /** Calls a function that must fail, and returns its error. */
    suspend fun fail(action: EscapeAction, vararg arguments: String): AppFunctionException =
        assertIs<ExecuteAppFunctionResponse.Error>(execute(action, *arguments), action.functionName).error

    private suspend fun success(action: EscapeAction, vararg arguments: String): AppFunctionData {
        val response = execute(action, *arguments)
        if (response is ExecuteAppFunctionResponse.Error) {
            // Only the text: Gradle hangs if a failure holds an exception that it can't pass between processes.
            throw AssertionError("${action.functionName}(${arguments.joinToString()}) failed: ${response.error}")
        }
        return assertIs<ExecuteAppFunctionResponse.Success>(response).returnValue
    }

    private companion object {
        const val RESULT = ExecuteAppFunctionResponse.Success.PROPERTY_RETURN_VALUE
    }
}
