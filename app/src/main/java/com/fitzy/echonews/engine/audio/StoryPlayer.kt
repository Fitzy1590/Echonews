package com.fitzy.echonews.engine.audio

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.util.UnstableApi

/** Makes next/previous (lock screen, notification, headset) move between stories instead of audio chunks. */
@androidx.annotation.OptIn(UnstableApi::class)
class StoryPlayer(private val c: PlaylistController) : ForwardingPlayer(c.player) {
    override fun seekToNext() = c.nextStory()
    override fun seekToNextMediaItem() = c.nextStory()
    override fun seekToPrevious() = c.previousStory()
    override fun seekToPreviousMediaItem() = c.previousStory()
}
