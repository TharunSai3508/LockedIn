package com.tharunsaiputta.lockedin.appfunctions

import android.content.Context
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionName
import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import com.tharunsaiputta.lockedin.session.FunctionSwitch
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Switches functions through Android's AppFunction manager. */
class SystemFunctionSwitch(private val packageName: String, manager: () -> AppFunctionManager?) : FunctionSwitch {

    /** Null where AppFunctions don't exist, such as in a work profile. */
    private val manager by lazy(manager)

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(context.packageName, { AppFunctionManager.getInstance(context) })

    override suspend fun states(): Map<EscapeAction, Boolean> {
        val names = EscapeAction.entries.map { AppFunctionName(packageName, it.functionId) }
        val actionsById = EscapeAction.entries.associateBy { it.functionId }
        return manager?.getAppFunctionStates(names).orEmpty()
            .associate { actionsById.getValue(it.functionName.functionIdentifier) to it.isEnabled }
    }

    override suspend fun setEnabled(action: EscapeAction, enabled: Boolean) {
        val state = if (enabled) {
            AppFunctionManager.APP_FUNCTION_STATE_ENABLED
        } else {
            AppFunctionManager.APP_FUNCTION_STATE_DISABLED
        }
        manager?.setAppFunctionEnabled(action.functionId, state)
    }
}

/** The id under which Android knows this action's function. */
val EscapeAction.functionId: String
    get() = when (this) {
        EscapeAction.LOOK_AROUND -> GameAppFunctionService.FUNCTION_ID_LOOK_AROUND
        EscapeAction.INSPECT -> GameAppFunctionService.FUNCTION_ID_INSPECT
        EscapeAction.GET_INVENTORY -> GameAppFunctionService.FUNCTION_ID_GET_INVENTORY
        EscapeAction.PICK_UP -> GameAppFunctionService.FUNCTION_ID_PICK_UP
        EscapeAction.USE_ITEM -> GameAppFunctionService.FUNCTION_ID_USE_ITEM
        EscapeAction.COMBINE_ITEMS -> GameAppFunctionService.FUNCTION_ID_COMBINE_ITEMS
        EscapeAction.OPERATE -> GameAppFunctionService.FUNCTION_ID_OPERATE
        EscapeAction.ENTER_CODE -> GameAppFunctionService.FUNCTION_ID_ENTER_CODE
        EscapeAction.ASK_FOR_HINT -> GameAppFunctionService.FUNCTION_ID_ASK_FOR_HINT
        EscapeAction.OPEN_DOOR -> GameAppFunctionService.FUNCTION_ID_OPEN_DOOR
        EscapeAction.MOVE_TO -> GameAppFunctionService.FUNCTION_ID_MOVE_TO
        EscapeAction.ANSWER_RIDDLE -> GameAppFunctionService.FUNCTION_ID_ANSWER_RIDDLE
        EscapeAction.ESCAPE -> GameAppFunctionService.FUNCTION_ID_ESCAPE
    }
