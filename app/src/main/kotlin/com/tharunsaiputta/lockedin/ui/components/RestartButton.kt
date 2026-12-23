package com.tharunsaiputta.lockedin.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.ui.theme.Type

/** Asks first, because a restart gives up the current game. */
@Composable
fun RestartButton(onRestart: () -> Unit, modifier: Modifier = Modifier) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    PlainButton(stringResource(R.string.restart), { isAsking = true }, modifier)
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.restart_title), style = Type.Title) },
            text = { Text(stringResource(R.string.restart_text)) },
            confirmButton = {
                TextButton(onClick = { isAsking = false; onRestart() }) { Text(stringResource(R.string.restart_confirm)) }
            },
            dismissButton = { TextButton(onClick = { isAsking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
