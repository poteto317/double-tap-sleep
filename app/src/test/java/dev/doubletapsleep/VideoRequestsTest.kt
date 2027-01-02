package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRequestsTest {
    private var now = 500L
    private val requests = VideoRequests { now }
    private val events = mutableListOf<String>()

    private fun request(): String = requests.reserve { events.add("failed") }

    private fun attach(id: String) = requests.attach(id) { events.add("close") }

    private fun start(id: String) = requests.activate(id) { events.add("stop") }

    @Test
    fun lateActivityCannotAttachEvenIfTheTimerIsStillQueued() {
        val id = request()
        now += 3_000L
        assertFalse(attach(id))
        assertFalse(requests.stop())
        assertEquals(listOf("failed"), events)
    }

    @Test
    fun expiryDuringPromotionClosesOnceAndAllowsRetry() {
        val id = request()
        assertTrue(attach(id))
        now += 2_999L
        assertTrue(requests.canStart(id))
        now++
        assertFalse(requests.canStart(id))
        assertFalse(start(id))
        requests.cancel(id)
        assertEquals(listOf("close", "failed"), events)
        val next = request()
        assertTrue(attach(next))
        assertTrue(start(next))
    }

    @Test
    fun secondTapBeforeActivityLaunchCancelsTheRequest() {
        val id = request()
        assertTrue(requests.stop())
        assertFalse(attach(id))
        assertFalse(requests.canStart(id))
        assertFalse(requests.stop())
        assertEquals(listOf("failed"), events)
    }

    @Test
    fun startFailureOrTimeoutClosesTheActivityOnlyOnce() {
        val id = request()
        assertFalse(requests.canStart(id))
        assertTrue(attach(id))
        assertTrue(requests.canStart(id))
        requests.cancel(id)
        requests.cancel(id)
        assertFalse(requests.canStart(id))
        assertEquals(listOf("close", "failed"), events)
    }

    @Test
    fun stopWhileStartingCannotBeUndoneByLateServiceCommand() {
        val id = request()
        attach(id)
        assertTrue(requests.stop())
        val next = request()
        assertTrue(attach(next))
        assertFalse(requests.canStart(id))
        assertTrue(requests.canStart(next))
        assertEquals(listOf("close", "failed"), events)
    }

    @Test
    fun stopFromNotificationAndMoreTapsWhileSavingAreConsumedOnce() {
        val id = request()
        attach(id)
        start(id)
        requests.cancel(id)
        assertFalse(requests.canStart(id))
        assertTrue(requests.stop(id))
        assertTrue(requests.stop())
        assertEquals(listOf("close", "stop"), events)
        requests.complete(id)
        assertFalse(requests.stop())
    }

    @Test
    fun staleNotificationAndCompletionCannotAffectNextRecording() {
        val old = request()
        attach(old)
        start(old)
        requests.complete(old)
        val id = request()
        attach(id)
        start(id)
        requests.complete(old)
        assertFalse(requests.stop(old))
        assertEquals(listOf("close", "close"), events)
        assertTrue(requests.stop())
        assertEquals("stop", events.last())
    }
}
