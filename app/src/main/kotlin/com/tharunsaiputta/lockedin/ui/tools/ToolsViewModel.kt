package com.tharunsaiputta.lockedin.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tharunsaiputta.lockedin.appfunctions.FunctionCatalog
import com.tharunsaiputta.lockedin.appfunctions.FunctionInfo
import com.tharunsaiputta.lockedin.core.trace.IncomingCallLog
import com.tharunsaiputta.lockedin.core.trace.Outcome
import com.tharunsaiputta.lockedin.core.trace.TraceEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class Tool(val function: FunctionInfo, val isJustUnlocked: Boolean)

@HiltViewModel
class ToolsViewModel @Inject constructor(catalog: FunctionCatalog, callLog: IncomingCallLog) : ViewModel() {
    /** Asked again and again while the screen is open, because functions can also be switched from outside the app. */
    private val functions = flow {
        while (true) {
            emit(catalog.functions())
            delay(REFRESH_MILLIS)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Null until Android has answered for the first time. */
    val tools: StateFlow<List<Tool>?> = combine(functions, callLog.events) { functions, events ->
        val latest = events.asReversed().firstNotNullOfOrNull { event ->
            ((event as? TraceEvent.Call)?.outcome as? Outcome.Success)?.unlocked?.takeIf { it.isNotEmpty() }
        }.orEmpty()
        functions.map { Tool(it, isJustUnlocked = it.isEnabled && it.name in latest) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private companion object {
        const val REFRESH_MILLIS = 1_000L
    }
}
