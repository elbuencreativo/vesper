package com.minimal.tvlauncher.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.tvlauncher.data.LocalSpotifyRepository
import com.minimal.tvlauncher.data.SpotifyInfo
import kotlinx.coroutines.delay

private const val SPOTIFY_PACKAGE = "com.spotify.tv.android"
private const val POLL_MS = 5_000L

/**
 * Tarjeta alargada con lo que suena en Spotify (en esta TV o en cualquier otro dispositivo de la cuenta).
 * Pulsarla abre la app de Spotify de la TV. Sin autorización, sin red o sin nada sonando no se dibuja.
 */
@Composable
fun SpotifyCard(modifier: Modifier = Modifier, interactive: Boolean = true) {
    val repo = LocalSpotifyRepository.current ?: return
    val context = LocalContext.current
    val info by produceState<SpotifyInfo?>(null) {
        while (true) {
            value = repo.nowPlaying()
            delay(POLL_MS)
        }
    }
    val i = info ?: return
    val posters = LocalPosterLoader.current
    val cover by produceState<ImageBitmap?>(null, i.coverUrl) { value = i.coverUrl?.let { posters.load(it) } }
    val shape = RoundedCornerShape(10.dp)
    val body: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxSize().background(Palette.Surface.copy(alpha = 0.7f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).background(Palette.SurfaceHigh)) {
                cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.Center) {
                Label(i.title, color = Palette.Text, size = 12.sp, weight = FontWeight.Medium, maxLines = 1)
                if (i.subtitle.isNotEmpty()) Label(i.subtitle, color = Palette.TextMuted, size = 10.sp, maxLines = 1)
                val where = listOfNotNull(if (i.playing) null else "En pausa", i.device).joinToString(" · ")
                    .ifEmpty { if (i.playing) "Sonando" else "En pausa" }
                Label(where, color = Palette.Accent.copy(alpha = 0.85f), size = 9.sp, maxLines = 1)
            }
        }
    }
    if (interactive) {
        FocusTile(
            shape, modifier.width(300.dp).height(52.dp),
            onClick = {
                val pm = context.packageManager
                val intent: Intent? = pm.getLeanbackLaunchIntentForPackage(SPOTIFY_PACKAGE) ?: pm.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
                intent?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
        ) { _ -> body() }
    } else {
        // En el modo "ver obra" solo informa: cualquier botón sale del modo.
        Box(modifier.width(300.dp).height(52.dp).clip(shape)) { body() }
    }
}
