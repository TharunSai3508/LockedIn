package com.tharunsaiputta.lockedin.demo

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Takes [BridgeCommands] from adb. The action is the command's name and the extras are its arguments:
 *
 * `am broadcast --include-stopped-packages -n <package>/.demo.BridgeReceiver -a HELLO --es agent "Some agent"`
 *
 * The result is -1 with an answer if it worked, and 0 with the reason if it didn't.
 */
class BridgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val commands = EntryPointAccessors.fromApplication(context, DemoEntryPoint::class.java).commands()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val answer = commands.run(intent.action.orEmpty(), intent::getStringExtra)
                pending.setResult(Activity.RESULT_OK, answer, null)
            } catch (e: IllegalArgumentException) {
                pending.setResult(Activity.RESULT_CANCELED, e.message, null)
            } finally {
                pending.finish()
            }
        }
    }
}
