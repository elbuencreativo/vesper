package com.minimal.tvlauncher.ui

import androidx.compose.runtime.Recomposer
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * Recompositor propio con la escala de animación fija en 1: Vesper mantiene sus animaciones aunque
 * en Opciones de desarrollador las animaciones del sistema estén apagadas (Compose, por defecto,
 * las salta al estado final cuando la escala es 0).
 */
@OptIn(InternalComposeUiApi::class)
fun LifecycleOwner.fixedMotionRecomposer(): Recomposer {
    val scale = object : MotionDurationScale { override val scaleFactor: Float = 1f }
    val recomposer = Recomposer(AndroidUiDispatcher.Main + scale)
    lifecycleScope.launch(AndroidUiDispatcher.Main) {
        recomposer.runRecomposeAndApplyChanges() // se cancela con la actividad
    }
    return recomposer
}
