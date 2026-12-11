package com.minimal.tvlauncher.actions

import android.service.notification.NotificationListenerService

/**
 * Vacío a propósito: Android solo deja leer las sesiones de medios (qué suena) a una app con acceso a notificaciones.
 * Vesper no lee ni guarda ninguna notificación.
 */
class NowPlayingListener : NotificationListenerService()
