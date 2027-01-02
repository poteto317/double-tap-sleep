package dev.doubletapsleep

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRecordingTest {
    private val events = mutableListOf<String>()
    private val errors = mutableListOf<Exception>()
    private var failOn = setOf<String>()
    private var duringStart: () -> Unit = {}

    private fun record(event: String) {
        events.add(event)
        if (event in failOn) {
            if (event == "close" || event == "publish") throw IOException(event)
            throw IllegalStateException(event)
        }
    }

    private val output = object : VideoOutput {
        override fun start() {
            record("start")
            duringStart()
        }
        override fun stop() = record("stop")
        override fun release() = record("release")
        override fun closeFile() = record("close")
        override fun publish() = record("publish")
        override fun discard() = record("discard")
    }
    private val recording = VideoRecording(output, { record("camera") }) { errors.add(it) }

    @Test
    fun stopsOnlyOnceAndPublishesAfterClosingTheFile() {
        assertTrue(recording.start())
        assertFalse(recording.start())
        assertEquals(VideoResult.SAVED, recording.finish(interrupted = false))
        assertNull(recording.finish(interrupted = true))
        assertEquals(listOf("start", "stop", "release", "camera", "close", "publish"), events)
    }

    @Test
    fun cancelWhilePreparingCannotStartLater() {
        assertEquals(VideoResult.FAILED, recording.finish(interrupted = false))
        assertFalse(recording.start())
        assertEquals(listOf("release", "camera", "close", "discard"), events)
    }

    @Test
    fun timeoutInsideStartStopsAndDiscardsEvenIfTheFileIsValid() {
        var now = 7_999L
        duringStart = { now = 8_000L }
        assertFalse(recording.start { videoStartAllowed(now, 8_000L, stopRequested = false) })
        assertEquals(VideoResult.FAILED, recording.finish(interrupted = true))
        assertEquals(listOf("start", "stop", "release", "camera", "close", "discard"), events)
    }

    @Test
    fun stopRequestedInsideStartNeverPublishesTheRecording() {
        var stopRequested = false
        duringStart = { stopRequested = true }
        assertFalse(recording.start { videoStartAllowed(1L, 8_000L, stopRequested) })
        assertEquals(VideoResult.FAILED, recording.finish(interrupted = false))
        assertNull(recording.finish(interrupted = true))
        assertEquals(listOf("start", "stop", "release", "camera", "close", "discard"), events)
    }

    @Test
    fun interruptionKeepsTheCompletedPortion() {
        recording.start()
        assertEquals(VideoResult.CUT_SHORT, recording.finish(interrupted = true))
        assertEquals("publish", events.last())
    }

    @Test
    fun invalidVideoIsDiscardedEvenIfOtherCleanupFails() {
        failOn = setOf("stop", "release", "camera", "discard")
        recording.start()
        assertEquals(VideoResult.FAILED, recording.finish(interrupted = true))
        assertEquals(listOf("start", "stop", "release", "camera", "close", "discard"), events)
        assertEquals(listOf("stop", "release", "camera", "discard"), errors.map { it.message })
    }

    @Test
    fun completedVideoIsKeptIfOnlyCameraCleanupFails() {
        failOn = setOf("camera")
        recording.start()
        assertEquals(VideoResult.SAVED, recording.finish(interrupted = false))
        assertEquals("publish", events.last())
        assertEquals("camera", errors.single().message)
    }

    @Test
    fun failedClosePreventsPublication() {
        failOn = setOf("close")
        recording.start()
        assertEquals(VideoResult.NOT_SAVED, recording.finish(interrupted = false))
        assertEquals(listOf("close", "discard"), events.takeLast(2))
    }

    @Test
    fun failedPublicationNeverReportsSuccess() {
        failOn = setOf("publish")
        recording.start()
        assertEquals(VideoResult.NOT_SAVED, recording.finish(interrupted = true))
        assertEquals(listOf("publish", "discard"), events.takeLast(2))
    }
}
