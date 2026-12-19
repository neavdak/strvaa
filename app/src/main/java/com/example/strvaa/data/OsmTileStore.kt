package com.example.strvaa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/**
 * Lightweight on-demand OpenStreetMap Slippy tile loader with memory + disk cache.
 * Only performs network requests when the user explicitly toggles the street-map overlay ON.
 */
object OsmTileStore {
    private val memoryCache = LruCache<String, Bitmap>(40)
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())

    fun peek(z: Int, x: Int, y: Int): Bitmap? = memoryCache.get(key(z, x, y))

    suspend fun load(context: Context, z: Int, x: Int, y: Int): Bitmap? {
        val k = key(z, x, y)
        memoryCache.get(k)?.let { return it }
        if (!inFlight.add(k)) return null
        return try {
            withContext(Dispatchers.IO) {
                val cacheDir = File(context.cacheDir, "osm_tiles/$z/$x")
                val diskFile = File(cacheDir, "$y.png")
                if (diskFile.exists() && diskFile.length() > 100L) {
                    BitmapFactory.decodeFile(diskFile.absolutePath)?.let { bmp ->
                        memoryCache.put(k, bmp)
                        return@withContext bmp
                    }
                }
                val url = URL("https://tile.openstreetmap.org/$z/$x/$y.png")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "StrvaaAndroid/1.0 (personal offline-first path tracker)")
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                    runCatching {
                        cacheDir.mkdirs()
                        FileOutputStream(diskFile).use { it.write(bytes) }
                    }
                    memoryCache.put(k, bmp)
                    bmp
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(k)
        }
    }

    private fun key(z: Int, x: Int, y: Int): String = "$z/$x/$y"
}
