package com.minimal.tvlauncher

import android.media.session.PlaybackState
import com.minimal.tvlauncher.data.isNowPlayingAccessEnabled
import com.minimal.tvlauncher.data.playingFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyTest {
    private val pkg = "com.minimal.tvlauncher"

    @Test fun accessDetectsOurListener() {
        assertTrue(isNowPlayingAccessEnabled("$pkg/$pkg.actions.NowPlayingListener", pkg))
        assertTrue(isNowPlayingAccessEnabled("com.otra/.X:$pkg/.actions.NowPlayingListener", pkg))
        assertFalse(isNowPlayingAccessEnabled("com.otra/.X", pkg))
        assertFalse(isNowPlayingAccessEnabled(null, pkg))
        assertFalse(isNowPlayingAccessEnabled("", pkg))
    }

    @Test fun playbackStates() {
        assertEquals(true, playingFor(PlaybackState.STATE_PLAYING))
        assertEquals(true, playingFor(PlaybackState.STATE_BUFFERING))
        assertEquals(false, playingFor(PlaybackState.STATE_PAUSED))
        assertNull(playingFor(PlaybackState.STATE_STOPPED))
        assertNull(playingFor(PlaybackState.STATE_NONE))
        assertNull(playingFor(null))
    }
}
