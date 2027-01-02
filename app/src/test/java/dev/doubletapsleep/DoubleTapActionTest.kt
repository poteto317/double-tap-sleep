package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Test

class DoubleTapActionTest {

    @Test
    fun savedKeyRestoresSameAction() {
        DoubleTapAction.entries.forEach { assertEquals(it, DoubleTapAction.fromKey(it.key)) }
    }

    /** 値を変えると、更新前に選ばれていた動作が、何も知らされずスリープに戻る。 */
    @Test
    fun savedKeysNeverChange() {
        val expected = mapOf(
            DoubleTapAction.SLEEP to "sleep",
            DoubleTapAction.SCREENSHOT to "screenshot",
            DoubleTapAction.FLASHLIGHT to "flashlight",
            DoubleTapAction.LAUNCH_APP to "launch_app",
            DoubleTapAction.CAMERA to "camera",
            DoubleTapAction.TAKE_PHOTO to "take_photo",
            DoubleTapAction.RECORD_VIDEO to "record_video",
            DoubleTapAction.ASSISTANT to "assistant",
            DoubleTapAction.VOLUME_PANEL to "volume_panel",
            DoubleTapAction.AUTO_ROTATE to "auto_rotate",
            DoubleTapAction.TETHERING to "tether_settings",
        )
        assertEquals(expected, DoubleTapAction.entries.associateWith { it.key })
    }

    @Test
    fun declarationOrderMatchesMenuOrder() {
        val expected = listOf(
            DoubleTapAction.SLEEP,
            DoubleTapAction.ASSISTANT,
            DoubleTapAction.TETHERING,
            DoubleTapAction.AUTO_ROTATE,
            DoubleTapAction.FLASHLIGHT,
            DoubleTapAction.LAUNCH_APP,
            DoubleTapAction.CAMERA,
            DoubleTapAction.TAKE_PHOTO,
            DoubleTapAction.RECORD_VIDEO,
            DoubleTapAction.VOLUME_PANEL,
            DoubleTapAction.SCREENSHOT,
        )
        assertEquals(expected, DoubleTapAction.entries.toList())
    }

    @Test
    fun missingOrUnknownKeyFallsBackToSleep() {
        assertEquals(DoubleTapAction.SLEEP, DoubleTapAction.fromKey(null))
        assertEquals(DoubleTapAction.SLEEP, DoubleTapAction.fromKey("removed_action"))
    }
}
