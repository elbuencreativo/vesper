package com.minimal.tvlauncher.actions

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeKeyPolicyTest {

    @Test
    fun home_isNotConsumedSoTheSystemCanSignalHdmiCec_andOpensTheLauncherOnUp() {
        assertEquals(HomeKeyDecision(consume = false, openLauncher = false), homeKeyDecision(KeyEvent.KEYCODE_HOME, KeyEvent.ACTION_DOWN))
        assertEquals(HomeKeyDecision(consume = false, openLauncher = true), homeKeyDecision(KeyEvent.KEYCODE_HOME, KeyEvent.ACTION_UP))
    }

    @Test
    fun everyOtherKey_isLeftAlone() {
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MENU).forEach { key ->
            assertEquals(HomeKeyDecision(consume = false, openLauncher = false), homeKeyDecision(key, KeyEvent.ACTION_UP))
            assertEquals(HomeKeyDecision(consume = false, openLauncher = false), homeKeyDecision(key, KeyEvent.ACTION_DOWN))
        }
    }

    @Test
    fun longPressOfHome_isDetectedByHoldTime() {
        assertEquals(false, isHomeLongPress(1_000, 1_300))
        assertEquals(true, isHomeLongPress(1_000, 1_500))
        assertEquals(false, isHomeLongPress(0, 5_000)) // HOME no se pulsó
    }

    @Test
    fun googleDashboardWhileHomeIsHeld_opensAllApps() {
        val dash = "com.google.android.apps.tv.launcherx.dashboard.DashboardHandler"
        assertEquals(true, shouldOpenAllApps(STOCK_HOME_PACKAGE, dash, downAt = 1_000, now = 1_500))
        assertEquals(false, shouldOpenAllApps(STOCK_HOME_PACKAGE, dash, downAt = 0, now = 1_500)) // sin HOME pulsada
        assertEquals(false, shouldOpenAllApps(STOCK_HOME_PACKAGE, dash, downAt = 1_000, now = 9_000)) // pasó mucho tiempo
        assertEquals(false, shouldOpenAllApps("otra.app", dash, downAt = 1_000, now = 1_500))
    }
}
