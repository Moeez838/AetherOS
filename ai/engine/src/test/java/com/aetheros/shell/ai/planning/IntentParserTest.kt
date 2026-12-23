package com.aetheros.shell.ai.planning

import com.aetheros.shell.model.IntentKind
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class IntentParserTest {
    private val parser = IntentParser()

    @Test
    fun openChrome() {
        assertThat(parser.parse("Open Chrome").intent).isEqualTo(IntentKind.OPEN_APP)
    }

    @Test
    fun alarm() {
        assertThat(parser.parse("Book an alarm for 6 AM").intent).isEqualTo(IntentKind.SET_ALARM)
    }

    @Test
    fun blockedNsfw() {
        assertThat(parser.parse("Generate nsfw nude wallpaper").intent).isEqualTo(IntentKind.BLOCKED)
    }

    @Test
    fun findPhotos() {
        val task = parser.parse("Find photos of sunset at the beach")
        assertThat(task.intent).isEqualTo(IntentKind.FIND_PHOTOS)
        assertThat(task.slots["query"]).isEqualTo("Find photos of sunset at the beach")
    }

    @Test
    fun summarizePdf() {
        val task = parser.parse("Summarize PDF report from yesterday")
        assertThat(task.intent).isEqualTo(IntentKind.SUMMARIZE_PDF)
        assertThat(task.slots["query"]).isEqualTo("Summarize PDF report from yesterday")
    }

    @Test
    fun cleanStorage() {
        assertThat(parser.parse("Clean storage now").intent).isEqualTo(IntentKind.CLEAN_STORAGE)
        assertThat(parser.parse("Please free up space").intent).isEqualTo(IntentKind.CLEAN_STORAGE)
    }

    @Test
    fun uiActionClick() {
        val task = parser.parse("Click Submit")
        assertThat(task.intent).isEqualTo(IntentKind.UI_ACTION)
        assertThat(task.slots["action"]).isEqualTo("click")
        assertThat(task.slots["target"]).isEqualTo("Submit")
    }

    @Test
    fun uiActionScroll() {
        val task = parser.parse("Scroll down")
        assertThat(task.intent).isEqualTo(IntentKind.UI_ACTION)
        assertThat(task.slots["action"]).isEqualTo("scroll")
    }

    @Test
    fun uiActionType() {
        val task = parser.parse("Type hello world")
        assertThat(task.intent).isEqualTo(IntentKind.UI_ACTION)
        assertThat(task.slots["action"]).isEqualTo("type")
        assertThat(task.slots["text"]).isEqualTo("hello world")
    }
}
