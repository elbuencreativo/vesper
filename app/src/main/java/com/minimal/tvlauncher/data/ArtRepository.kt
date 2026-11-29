package com.minimal.tvlauncher.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.minimal.tvlauncher.idle.ArtRotation
import com.minimal.tvlauncher.idle.ArtWork
import com.minimal.tvlauncher.idle.parseArtJson
import com.minimal.tvlauncher.ui.sampleSizeFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fondos de la app: obras de la National Gallery empaquetadas en assets/art y, según [source], paisajes de anime
 * de Wallhaven. Si el anime no está disponible (sin red, sin imágenes guardadas) se usa arte: nunca se queda sin fondo.
 */
class ArtRepository(private val context: Context) {
    private val works: List<ArtWork> by lazy {
        runCatching {
            parseArtJson(context.assets.open("art/art.json").bufferedReader().use { it.readText() })
        }.getOrDefault(emptyList())
    }
    private val rotation by lazy { ArtRotation(works) }
    private val anime by lazy { WallhavenRepository(context) }
    private var turn = 0

    @Volatile var source: WallpaperSource = WallpaperSource.Art

    fun all(): List<ArtWork> = works

    /** Siguiente obra de la rotación, o null si no hay arte. */
    fun next(): ArtWork? = rotation.next()

    /** Siguiente fondo según la fuente elegida; con "ambos" se alternan. */
    suspend fun nextWork(): ArtWork? {
        val useAnime = when (source) {
            WallpaperSource.Art -> false
            WallpaperSource.Anime -> true
            WallpaperSource.Both -> (turn++ % 2 == 0)
        }
        return (if (useAnime) runCatching { anime.next() }.getOrNull() else null) ?: next()
    }

    suspend fun loadBitmap(work: ArtWork): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val path = work.filePath
            if (path != null) decodeFile(path)
            else context.assets.open(work.assetPath).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }.getOrNull()
    }

    /** Imagen descargada, reducida a ~pantalla completa para no gastar memoria. */
    private fun decodeFile(path: String): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, 1920) }
        return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
    }
}
