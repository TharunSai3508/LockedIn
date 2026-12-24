package com.tharunsaiputta.lockedin.demo

import android.app.appfunctions.AppFunctionException
import android.app.appfunctions.AppFunctionManager
import android.app.appfunctions.ExecuteAppFunctionRequest
import android.app.appfunctions.ExecuteAppFunctionResponse
import android.app.appsearch.GenericDocument
import android.content.Context
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.appfunctions.AppFunctionName
import androidx.appfunctions.AppFunctionSearchSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Lists and calls the app's own functions, for devices on API 36.0, whose adb shell has no command for it.
 *
 * Calls still go through Android, which checks that the function is enabled. But Android sees the app as the caller.
 */
class OwnFunctions @Inject constructor(@param:ApplicationContext private val context: Context) {

    /** Every function with its name, description, parameters and whether it is enabled. */
    suspend fun list(): JsonElement {
        val manager = androidx.appfunctions.AppFunctionManager.getInstance(context) ?: return JsonArray(emptyList())
        val found = manager.searchAppFunctions(AppFunctionSearchSpec(packageNames = setOf(context.packageName)))
        val states = manager.getAppFunctionStates(found.map { AppFunctionName(context.packageName, it.id) })
            .associate { it.functionName.functionIdentifier to it.isEnabled }
        return buildJsonArray {
            for (function in found.sortedBy { it.id }) {
                add(
                    buildJsonObject {
                        put("id", function.id)
                        put("description", function.description)
                        put("enabled", states[function.id] ?: false)
                        put(
                            "parameters",
                            buildJsonArray {
                                function.parameters.forEach { parameter ->
                                    add(
                                        buildJsonObject {
                                            put("name", parameter.name)
                                            put("description", parameter.description)
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }
    }

    /**
     * Runs [call], a JSON object with the id of a "function" and its "parameters". Returns what the shell command would
     * print, or an object with the error's code and message.
     */
    suspend fun execute(call: String): JsonElement {
        val manager = context.getSystemService(AppFunctionManager::class.java)
            ?: return error(AppFunctionException.ERROR_SYSTEM_ERROR, "This device has no AppFunctions.")
        val request = try {
            val (id, parameters) = Json.decodeFromString<Call>(call)
            ExecuteAppFunctionRequest.Builder(context.packageName, id).setParameters(documentOf(parameters)).build()
        } catch (e: IllegalArgumentException) { // Includes broken JSON.
            return error(AppFunctionException.ERROR_INVALID_ARGUMENT, "Bad call: ${e.message}")
        }
        return suspendCancellableCoroutine { continuation ->
            val cancellation = CancellationSignal()
            continuation.invokeOnCancellation { cancellation.cancel() }
            manager.executeAppFunction(
                request,
                Runnable::run,
                cancellation,
                object : OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> {
                    override fun onResult(result: ExecuteAppFunctionResponse) =
                        continuation.resume(jsonOf(result.resultDocument))

                    override fun onError(error: AppFunctionException) =
                        continuation.resume(error(error.errorCode, error.errorMessage.orEmpty()))
                },
            )
        }
    }

    @Serializable
    private data class Call(val function: String, val parameters: JsonObject = JsonObject(emptyMap()))

    private fun error(code: Int, message: String) = buildJsonObject {
        put("errorCode", code)
        put("errorMessage", message)
    }

    private fun documentOf(values: JsonObject): GenericDocument {
        val document = GenericDocument.Builder<GenericDocument.Builder<*>>("", "", "")
        for ((name, value) in values) {
            val primitive = value as? JsonPrimitive ?: throw IllegalArgumentException("$name must be a single value")
            val number = primitive.longOrNull
            val fraction = primitive.doubleOrNull
            val flag = primitive.booleanOrNull
            when {
                primitive.isString -> document.setPropertyString(name, primitive.content)
                flag != null -> document.setPropertyBoolean(name, flag)
                number != null -> document.setPropertyLong(name, number)
                fraction != null -> document.setPropertyDouble(name, fraction)
                else -> throw IllegalArgumentException("$name must not be null")
            }
        }
        return document.build()
    }

    private fun jsonOf(document: GenericDocument): JsonObject = buildJsonObject {
        for (name in document.propertyNames) {
            val values = when (val property = document.getProperty(name)) {
                is Array<*> -> property.toList()
                is LongArray -> property.toList()
                is DoubleArray -> property.toList()
                is BooleanArray -> property.toList()
                else -> emptyList()
            }
            put(name, JsonArray(values.mapNotNull(::jsonOfValue)))
        }
    }

    private fun jsonOfValue(value: Any?): JsonElement? = when (value) {
        is GenericDocument -> jsonOf(value)
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        else -> null
    }
}
