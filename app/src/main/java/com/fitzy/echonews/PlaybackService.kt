package com.fitzy.echonews

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.fitzy.echonews.engine.audio.StoryPlayer

/** Background audio: lock-screen / notification controls via Media3. The player itself is owned by the app singleton. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, StoryPlayer((application as EchoNewsApp).controller)).build()
        addSession(session!!) // no controller connects, so register here to get the media notification
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }
    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
}
