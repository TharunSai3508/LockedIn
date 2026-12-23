package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionName
import androidx.appfunctions.AppFunctionSearchSpec
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Gives access to Android's AppFunction manager. Null where AppFunctions don't exist, such as in a work profile. */
fun interface AppFunctionManagerSource {
    fun manager(): AppFunctionManager?
}

/** One of the app's functions, as callers find it. */
data class FunctionInfo(
    val name: String,
    val parameters: List<String>,
    /** The first sentence of what callers read about it. */
    val summary: String,
    val isEnabled: Boolean,
)

/** Reads back from Android what callers can discover. */
class FunctionCatalog @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val source: AppFunctionManagerSource,
) {
    /** In the order of play. Functions that Android hasn't indexed yet are missing. */
    suspend fun functions(): List<FunctionInfo> {
        val manager = source.manager() ?: return emptyList()
        val found = manager.searchAppFunctions(AppFunctionSearchSpec(packageNames = setOf(context.packageName)))
            .associateBy { it.id }
        val states = manager.getAppFunctionStates(found.keys.map { AppFunctionName(context.packageName, it) })
            .associate { it.functionName.functionIdentifier to it.isEnabled }
        return EscapeAction.entries.mapNotNull { action ->
            found[action.functionId]?.let { function ->
                FunctionInfo(
                    name = action.functionName,
                    parameters = function.parameters.map { it.name },
                    summary = function.description.replace('\n', ' ').substringBefore(". ").removeSuffix("."),
                    isEnabled = states[function.id] ?: false,
                )
            }
        }
    }
}
