package dev.doubletapsleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenTapJudgeTest {

    private var waiting = false
    private val judge = LockScreenTapJudge(
        startWaiting = { waiting = true },
        stopWaiting = { waiting = false },
    )

    @Test
    fun singleTouchDoesNotWait() {
        judge.onTouch(1_000)
        assertFalse(waiting)
    }

    @Test
    fun twoTouchesWithinTimeoutWait() {
        judge.onTouch(1_000)
        judge.onTouch(1_300)
        assertTrue(waiting)
    }

    @Test
    fun twoTouchesTooFarApartDoNotWait() {
        judge.onTouch(1_000)
        judge.onTouch(1_301)
        assertFalse(waiting)
    }

    @Test
    fun thirdTouchCancelsAndBecomesFirst() {
        judge.onTouch(1_000)
        judge.onTouch(1_150)
        judge.onTouch(1_300)
        assertFalse(waiting)
        judge.onTouch(1_450)
        assertTrue(waiting)
    }

    @Test
    fun cancelBetweenTouchesStartsOver() {
        judge.onTouch(1_000)
        judge.cancel()
        judge.onTouch(1_150)
        assertFalse(waiting)
        judge.onTouch(1_300)
        assertTrue(waiting)
    }

    @Test
    fun cancelAfterSecondTouchStartsOver() {
        judge.onTouch(1_000)
        judge.onTouch(1_150)
        judge.cancel()
        assertFalse(waiting)
        judge.onTouch(1_300)
        assertFalse(waiting)
    }
}
