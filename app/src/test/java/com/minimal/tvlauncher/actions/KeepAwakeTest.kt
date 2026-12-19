package com.minimal.tvlauncher.actions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAwakeTest {
    @Test fun onlyWhenSettingOnAndPlaying() {
        assertTrue(shouldKeepAwake(settingOn = true, spotifyPlaying = true))
        assertFalse(shouldKeepAwake(settingOn = true, spotifyPlaying = false)) // en pausa o nada: temporizador normal
        assertFalse(shouldKeepAwake(settingOn = false, spotifyPlaying = true))
        assertFalse(shouldKeepAwake(settingOn = false, spotifyPlaying = false))
    }
}
