package com.minimal.tvlauncher.actions

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.minimal.tvlauncher.HomeActivity

const val STOCK_HOME_PACKAGE = "com.google.android.apps.tv.launcherx"

data class HomeKeyDecision(val consume: Boolean, val openLauncher: Boolean)

/**
 * HOME abre el launcher al soltar, pero NO se consume: el sistema debe verla también. Es el sistema quien, al pulsar HOME,
 * avisa por HDMI-CEC al televisor ("One Touch Play": Active Source) para que cambie a la entrada del Onn.
 * Si se consumiera, el televisor ya no cambiaría de entrada. El resto de teclas no se tocan.
 */
fun homeKeyDecision(keyCode: Int, action: Int): HomeKeyDecision = when {
    keyCode != KeyEvent.KEYCODE_HOME -> HomeKeyDecision(consume = false, openLauncher = false)
    action == KeyEvent.ACTION_UP -> HomeKeyDecision(consume = false, openLauncher = true)
    else -> HomeKeyDecision(consume = false, openLauncher = false)
}

/** Pulsación larga de HOME: mantenida al menos este tiempo (el sistema abre su panel de ajustes hacia los 470 ms). */
const val HOME_LONG_PRESS_MS = 450L

fun isHomeLongPress(downAt: Long, now: Long): Boolean = downAt > 0 && now - downAt >= HOME_LONG_PRESS_MS

/**
 * ¿Está activo el servicio? [enabledServices] es el valor de Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
 * (componentes separados por ':'). Android lo apaga si se fuerza el cierre del app; por eso se muestra su estado.
 */
fun isHomeKeyServiceEnabled(enabledServices: String?, packageName: String): Boolean {
    if (enabledServices.isNullOrBlank()) return false
    val full = "$packageName/$packageName.actions.HomeKeyService"
    val short = "$packageName/.actions.HomeKeyService"
    return enabledServices.split(':').any { it.equals(full, ignoreCase = true) || it.equals(short, ignoreCase = true) }
}

/**
 * En Google TV la tecla HOME puede no pasar por el filtro de teclas: el sistema abre el home de Google.
 * Entonces se detecta que esa pantalla apareció y se redirige a Vesper. [suppressUntil] pausa la
 * redirección (el salvavidas de arranque cede al home de Google y no debe rebotar).
 */
fun shouldRedirectToLauncher(packageName: String?, className: String?, now: Long, suppressUntil: Long): Boolean =
    now >= suppressUntil &&
        packageName == STOCK_HOME_PACKAGE &&
        className?.let { it.endsWith(".home.HomeActivity") || it.endsWith(".home.VanillaModeHomeActivity") } == true

/**
 * Hace que HOME abra Vesper aunque el home de Google tenga prioridad. Solo mira teclas y qué
 * pantalla aparece (paquete y clase); no lee el contenido. El usuario debe activarlo en Accesibilidad.
 */
class HomeKeyService : AccessibilityService() {

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val decision = homeKeyDecision(event.keyCode, event.action)
        val now = SystemClock.elapsedRealtime()
        if (event.keyCode == KeyEvent.KEYCODE_HOME && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) homeDownAt = now
        // Tras una pulsación larga no se vuelve al inicio: se deja el panel de ajustes que abre el sistema.
        if (decision.openLauncher && !isHomeLongPress(homeDownAt, now)) {
            showCover()
            openLauncher()
            // El sistema abre el home de Google justo después; un segundo aviso llega ya encima de él y evita el parpadeo.
            handler.postDelayed({ openLauncher() }, SECOND_LAUNCH_MS)
        }
        if (decision.consume) return true
        return remoteKey(event)
    }

    /** Botones de acceso directo del control: en modo "aprender" se entregan al ajuste; si no, abren el app asignado. */
    private fun remoteKey(event: KeyEvent): Boolean {
        if (!RemoteKeys.isAssignable(event.keyCode)) return false
        val id = RemoteKeys.keyId(event.keyCode, event.scanCode)
        // Un botón recién aprendido: el resto de su pulsación (repeticiones y soltada) también se traga,
        // si no el sistema abriría su app de fábrica al soltarlo.
        if (id in swallowed) {
            if (event.action == KeyEvent.ACTION_UP) swallowed.remove(id)
            return true
        }
        RemoteKeys.learning?.let { learn ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                swallowed.add(id)
                if (event.repeatCount == 0) learn(id)
            }
            return true
        }
        if (!RemoteKeys.isEnabled(this)) return false
        val pkg = RemoteKeys.load(this)[id] ?: return false
        val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg) ?: packageManager.getLaunchIntentForPackage(pkg) ?: return false
        if (event.action == KeyEvent.ACTION_UP) startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (shouldRedirectToLauncher(event.packageName?.toString(), event.className?.toString(), SystemClock.elapsedRealtime(), suppressUntil)) {
            showCover()
            openLauncher()
        }
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var cover: View? = null
    private val hideCover = Runnable { removeCover() }

    /**
     * Pantalla negra por encima de todo mientras el sistema pasa por el home de Google: así no se ve.
     * Se quita cuando Vesper ya está delante ([coverDone]) y, por seguridad, a los 900 ms pase lo que pase.
     */
    private fun showCover() {
        runCatching {
            if (cover == null) {
                val v = View(this).apply { setBackgroundColor(Color.BLACK) }
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE,
                )
                (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
                cover = v
            }
            handler.removeCallbacks(hideCover)
            handler.postDelayed(hideCover, COVER_MAX_MS)
        }
    }

    private fun removeCover() {
        handler.removeCallbacks(hideCover)
        cover?.let { v -> runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } }
        cover = null
    }

    override fun onDestroy() {
        removeCover()
        instance = null
        super.onDestroy()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    private val swallowed = HashSet<String>()

    /** Cuándo se pulsó HOME por última vez (elapsedRealtime), para distinguir pulsación corta de larga. */
    private var homeDownAt = 0L

    override fun onInterrupt() = Unit

    private fun openLauncher() {
        val intent = Intent(this, HomeActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
    }

    companion object {
        private const val SECOND_LAUNCH_MS = 120L
        private const val COVER_MAX_MS = 900L
        private const val COVER_LINGER_MS = 150L

        @Volatile
        private var instance: HomeKeyService? = null

        /** Vesper ya está delante: se quita la pantalla negra (con un instante de margen para que dibuje). */
        fun coverDone() {
            val s = instance ?: return
            s.handler.removeCallbacks(s.hideCover)
            s.handler.postDelayed(s.hideCover, COVER_LINGER_MS)
        }

        @Volatile
        private var suppressUntil = 0L

        /** Pausa la redirección unos milisegundos (misma app/proceso que HomeActivity). */
        fun suppressRedirectFor(ms: Long) {
            suppressUntil = SystemClock.elapsedRealtime() + ms
        }
    }
}
