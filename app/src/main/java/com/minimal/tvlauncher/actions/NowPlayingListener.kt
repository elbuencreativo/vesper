package com.minimal.tvlauncher.actions

import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import com.minimal.tvlauncher.data.Prefs
import com.minimal.tvlauncher.data.SpotifyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** ¿Hay que mantener la pantalla encendida? Solo si el ajuste está activo y Spotify está sonando (no en pausa). */
fun shouldKeepAwake(settingOn: Boolean, spotifyPlaying: Boolean): Boolean = settingOn && spotifyPlaying

/**
 * Android solo deja leer las sesiones de medios (qué suena) a una app con acceso a notificaciones; Vesper no lee ni
 * guarda ninguna notificación. Aprovechando que este servicio vive en segundo plano, mientras Spotify suena mantiene la
 * pantalla encendida: sin imagen, el temporizador del sistema apagaba la TV (y por HDMI-CEC, el televisor) a los pocos minutos.
 */
class NowPlayingListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var repo: SpotifyRepository? = null
    private var lock: PowerManager.WakeLock? = null
    @Volatile private var settingOn = true

    private val tick = object : Runnable {
        override fun run() {
            check()
            handler.postDelayed(this, CHECK_MS)
        }
    }

    override fun onListenerConnected() {
        repo = SpotifyRepository(applicationContext)
        scope.launch { Prefs(applicationContext).display.collect { settingOn = it.keepAwakeWhilePlaying } }
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onListenerDisconnected() = stop()

    override fun onDestroy() {
        stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun check() {
        val playing = repo?.nowPlaying()?.playing == true
        if (shouldKeepAwake(settingOn, playing)) {
            val l = lock ?: (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "Vesper:musica").apply { setReferenceCounted(false) }.also { lock = it }
            l.acquire(LOCK_MS) // caduca solo: si este servicio muriera, la pantalla no queda encendida para siempre
        } else {
            release()
        }
    }

    private fun release() {
        lock?.let { if (it.isHeld) it.release() }
    }

    private fun stop() {
        handler.removeCallbacks(tick)
        release()
    }

    private companion object {
        const val CHECK_MS = 10_000L
        const val LOCK_MS = 35_000L
    }
}
