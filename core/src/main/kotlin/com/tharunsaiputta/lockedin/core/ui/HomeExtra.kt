package com.tharunsaiputta.lockedin.core.ui

import androidx.compose.runtime.Composable

/** A screen that an extension adds to the app. This build has none. */
interface HomeExtra {
    /** Unique and short. Also the text of the button on the Watch screen. */
    val label: String

    /** Shown at the top of Home in place of the assistant's status. */
    @Composable
    fun Link(open: () -> Unit)

    @Composable
    fun Screen(goBack: () -> Unit)
}
