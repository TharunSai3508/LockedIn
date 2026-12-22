package com.tharunsaiputta.lockedin.game

import kotlin.test.Test
import kotlin.test.assertEquals

class GameInfoTest {
    @Test
    fun `title is the app name`() {
        assertEquals("Locked In", GameInfo.TITLE)
    }
}
