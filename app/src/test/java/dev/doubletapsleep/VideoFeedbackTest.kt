package dev.doubletapsleep

import android.media.MediaActionSound
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoFeedbackTest {
    private val sounds = mutableListOf<Int>()
    private val messages = mutableListOf<Int>()
    private val errors = mutableListOf<RuntimeException>()

    @Test
    fun failedSoundsDoNotHideStartOrSaveMessages() {
        val feedback = VideoFeedback({ error("sound") }, messages::add, errors::add)

        feedback.started()
        feedback.finished(VideoResult.SAVED)

        assertEquals(listOf(R.string.video_started, R.string.video_saved), messages)
        assertEquals(listOf("sound", "sound"), errors.map { it.message })
    }

    @Test
    fun failedMessageDoesNotInterruptTheCaller() {
        val feedback = VideoFeedback(sounds::add, { error("message") }, errors::add)

        feedback.started()
        feedback.finished(VideoResult.CUT_SHORT)

        assertEquals(listOf(MediaActionSound.START_VIDEO_RECORDING, MediaActionSound.STOP_VIDEO_RECORDING), sounds)
        assertEquals(listOf("message", "message"), errors.map { it.message })
    }

    @Test
    fun distinguishesPartialAndUnusableFilesAndOnlyPlaysStopForSavedFiles() {
        val feedback = VideoFeedback(sounds::add, messages::add, errors::add)

        feedback.finished(VideoResult.CUT_SHORT)
        feedback.finished(VideoResult.NOT_SAVED)
        feedback.finished(VideoResult.FAILED)

        assertEquals(listOf(MediaActionSound.STOP_VIDEO_RECORDING), sounds)
        assertEquals(listOf(R.string.video_cut_short, R.string.video_save_failed, R.string.video_failed), messages)
        assertEquals(0, errors.size)
    }
}
