package com.minimal.tvlauncher.data

import android.content.Context
import com.minimal.tvlauncher.idle.ArtWork
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Elige de la lista de Wallhaven una imagen liviana y nítida que aún no esté guardada: JPEG o PNG,
 * entre 1920 y 2900 px de ancho y de 100 KB a [MAX_BYTES] (para no cargar la red ni la memoria de la TV).
 */
fun pickWallpaper(data: JSONArray, have: Set<String>, random: Random = Random()): JSONObject? =
    eligibleWallpapers(data, have).let { if (it.isEmpty()) null else it[random.nextInt(it.size)] }

/** Las imágenes de la lista que cumplen los requisitos de peso, formato y resolución, en orden aleatorio. */
fun eligibleWallpapers(data: JSONArray, have: Set<String>, random: Random = Random()): List<JSONObject> {
    val ok = (0 until data.length()).mapNotNull { data.optJSONObject(it) }.filter { w ->
        val width = w.optString("resolution").substringBefore('x').toIntOrNull() ?: 0
        val size = w.optLong("file_size")
        w.optString("id") !in have &&
            w.optString("file_type") in setOf("image/jpeg", "image/png") &&
            width in 1920..2900 && size in 100_000..MAX_BYTES &&
            w.optString("path").startsWith("https://")
    }
    return ok.shuffled(random)
}

private val PERSON_TAG = Regex("girl|boy|\\bman\\b|\\bmen\\b|woman|women|people|person|character|portrait|\\bface\\b|couple|cosplay|male|female|child|kid", RegexOption.IGNORE_CASE)

/** Un paisaje no lleva etiquetas de personas. [tags] son las etiquetas reales de la imagen en Wallhaven. */
fun isScenery(tags: List<String>): Boolean = tags.none { PERSON_TAG.containsMatchIn(it) }

const val MAX_BYTES = 3_500_000L

/**
 * Paisajes de anime de Wallhaven (https://wallhaven.cc), solo contenido seguro (purity=sfw) y sin personajes
 * (se excluyen las búsquedas "girl", "women"…). Las imágenes se guardan en la caché de la TV (tope [CACHE_LIMIT_BYTES]);
 * se muestra siempre una ya guardada y se descarga la siguiente en segundo plano. Sin red devuelve lo guardado o null.
 */
class WallhavenRepository(context: Context) {
    private val dir = File(context.cacheDir, "wallhaven-v2").apply { mkdirs() }
    init { File(context.cacheDir, "wallhaven").deleteRecursively() } // la caché anterior no se filtraba por etiquetas
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = Random()
    @Volatile private var filling = false
    private var lastShown: String? = null

    /** Una imagen guardada (si no hay ninguna, espera a descargar una) y lanza la descarga de la próxima. */
    suspend fun next(): ArtWork? {
        var cached = cachedFiles()
        if (cached.isEmpty()) {
            withTimeoutOrNull(FIRST_DOWNLOAD_MS) { withContext(Dispatchers.IO) { runCatching { downloadOne() } } }
            cached = cachedFiles()
        }
        topUp()
        val pool = cached.filter { it.nameWithoutExtension != lastShown }.ifEmpty { cached }
        val file = if (pool.isEmpty()) return null else pool[random.nextInt(pool.size)]
        lastShown = file.nameWithoutExtension
        return ArtWork(
            assetPath = "", title = "Paisaje de anime", artist = "Wallhaven", year = "",
            filePath = file.path, credit = "WALLHAVEN · ${file.nameWithoutExtension}",
        )
    }

    private fun cachedFiles(): List<File> = dir.listFiles { f -> f.isFile && !f.name.endsWith(".part") }?.toList().orEmpty()

    /** Mantiene un colchón de imágenes guardadas, una descarga a la vez. */
    private fun topUp() {
        if (filling || cachedFiles().size >= POOL_TARGET) return
        filling = true
        scope.launch {
            try { runCatching { downloadOne() } } finally { filling = false }
        }
    }

    private fun downloadOne() {
        val have = cachedFiles().map { it.nameWithoutExtension }.toSet()
        val query = QUERIES[random.nextInt(QUERIES.size)] + " -girl -girls -women -woman -boy -boys -man -men"
        val page = 1 + random.nextInt(3)
        val url = "$API?categories=010&purity=100&atleast=1920x1080&ratios=16x9&sorting=random&page=$page&q=${URLEncoder.encode(query, "UTF-8")}"
        val data = JSONObject(httpGet(url).bufferedReader().use { it.readText() }).optJSONArray("data") ?: return
        // Hasta 4 candidatas: se descarta cualquiera con personas entre sus etiquetas reales.
        val pick = eligibleWallpapers(data, have, random).take(4).firstOrNull { w ->
            runCatching { isScenery(tagsOf(w.getString("id"))) }.getOrDefault(false)
        } ?: return
        val ext = if (pick.optString("file_type") == "image/png") "png" else "jpg"
        val target = File(dir, "${pick.getString("id")}.$ext")
        val part = File(dir, "${target.name}.part")
        httpGet(pick.getString("path")).use { input -> part.outputStream().use { input.copyTo(it) } }
        if (part.length() > MAX_BYTES * 2) { part.delete(); return } // por si el tamaño anunciado mentía
        part.renameTo(target)
        trimCache()
    }

    private fun tagsOf(id: String): List<String> {
        val tags = JSONObject(httpGet("https://wallhaven.cc/api/v1/w/$id").bufferedReader().use { it.readText() })
            .optJSONObject("data")?.optJSONArray("tags") ?: return listOf("sin-etiquetas")
        return (0 until tags.length()).mapNotNull { tags.optJSONObject(it)?.optString("name") }
    }

    private fun httpGet(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS
        setRequestProperty("User-Agent", "Vesper/1.0")
    }.inputStream

    /** Borra las más viejas si la caché pasa del tope. */
    private fun trimCache() {
        val files = cachedFiles().sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= CACHE_LIMIT_BYTES) break
            if (f.nameWithoutExtension == lastShown) continue
            total -= f.length(); f.delete()
        }
    }

    private companion object {
        const val API = "https://wallhaven.cc/api/v1/search"
        val QUERIES = listOf("landscape", "city", "nature", "mountains")
        const val POOL_TARGET = 12
        const val CACHE_LIMIT_BYTES = 60L * 1024 * 1024
        const val TIMEOUT_MS = 15_000
        const val FIRST_DOWNLOAD_MS = 25_000L
    }
}
