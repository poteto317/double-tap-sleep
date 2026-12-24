package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Test

class DoubleTapActionTest {

    @Test
    fun savedKeyRestoresSameAction() {
        DoubleTapAction.entries.forEach { assertEquals(it, DoubleTapAction.fromKey(it.key)) }
    }

    @Test
    fun missingOrUnknownKeyFallsBackToSleep() {
        assertEquals(DoubleTapAction.SLEEP, DoubleTapAction.fromKey(null))
        assertEquals(DoubleTapAction.SLEEP, DoubleTapAction.fromKey("removed_action"))
    }
}
