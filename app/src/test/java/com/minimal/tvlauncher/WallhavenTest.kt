package com.minimal.tvlauncher

import com.minimal.tvlauncher.data.pickWallpaper
import com.minimal.tvlauncher.idle.ArtWork
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallhavenTest {
    private fun w(id: String, res: String, size: Long, type: String = "image/jpeg", path: String = "https://w.wallhaven.cc/full/$id.jpg") =
        """{"id":"$id","resolution":"$res","file_size":$size,"file_type":"$type","path":"$path"}"""

    @Test fun picksOnlyLightSharpImagesNotAlreadySaved() {
        val data = JSONArray(
            "[" + listOf(
                w("grande", "3840x2160", 8_000_000),      // pesa demasiado
                w("chica", "1280x720", 300_000),          // poca resolución
                w("guardada", "1920x1080", 500_000),      // ya la tenemos
                w("gif", "1920x1080", 500_000, "image/gif"),
                w("http", "1920x1080", 500_000, path = "http://x/a.jpg"), // sin https
                w("buena", "2560x1440", 1_200_000),
            ).joinToString(",") + "]",
        )
        assertEquals("buena", pickWallpaper(data, have = setOf("guardada"))?.getString("id"))
    }

    @Test fun nothingEligibleIsNull() {
        assertNull(pickWallpaper(JSONArray("[" + w("x", "800x600", 50_000) + "]"), emptySet()))
        assertNull(pickWallpaper(JSONArray("[]"), emptySet()))
    }

    @Test fun captionUsesCreditWhenGiven() {
        assertEquals("WALLHAVEN · abc", ArtWork("", "Paisaje", "Wallhaven", "", "/f", "WALLHAVEN · abc").caption)
        assertEquals("MONET · 1890 · NATIONAL GALLERY OF ART", ArtWork("a", "t", "Monet", "1890").caption)
    }

    @Test fun sceneryHasNoPeopleTags() {
        assertEquals(true, com.minimal.tvlauncher.data.isScenery(listOf("anime", "night", "cityscape", "neon")))
        assertEquals(false, com.minimal.tvlauncher.data.isScenery(listOf("anime", "anime boys", "city")))
        assertEquals(false, com.minimal.tvlauncher.data.isScenery(listOf("landscape", "schoolboys")))
        assertEquals(false, com.minimal.tvlauncher.data.isScenery(listOf("children")))
        assertEquals(true, com.minimal.tvlauncher.data.isScenery(listOf("mountains", "manga style"))) // "manga" no es "man"
    }
}
