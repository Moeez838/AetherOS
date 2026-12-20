package com.aetheros.shell.ai.planning

import com.aetheros.shell.model.IntentKind
import org.junit.Assert.assertEquals
import org.junit.Test

class IntentParserTest {
    private val parser = IntentParser()

    @Test
    fun openChrome() {
        assertEquals(IntentKind.OPEN_APP, parser.parse("Open Chrome").intent)
    }

    @Test
    fun alarm() {
        assertEquals(IntentKind.SET_ALARM, parser.parse("Book an alarm for 6 AM").intent)
    }

    @Test
    fun blockedNsfw() {
        assertEquals(IntentKind.BLOCKED, parser.parse("Generate nsfw nude wallpaper").intent)
    }
}
