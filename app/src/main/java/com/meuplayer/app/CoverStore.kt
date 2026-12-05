package com.meuplayer.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Capas de álbum e fotos de artista escolhidas por você (ficam guardadas dentro do app). */
object CoverStore {
    private fun dir(context: Context, name: String): File =
        File(context.filesDir, name).apply { mkdirs() }

    private fun fileName(key: String): String =
        Integer.toHexString(key.hashCode()) + "_" + key.length + ".jpg"

    fun albumFile(context: Context, albumKey: String): File =
        File(dir(context, "covers"), fileName(albumKey))

    fun artistFile(context: Context, artistKey: String): File =
        File(dir(context, "artists"), fileName(artistKey))

    /** Copia uma imagem da galeria (reduzida) para o arquivo [target]. */
    fun saveFromUri(context: Context, uri: Uri, target: File): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1200 && bounds.outHeight / (sample * 2) >= 1200) {
            sample *= 2
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (bmp == null) false else saveBitmap(bmp, target)
    } catch (e: Exception) {
        false
    }

    fun saveBitmap(bitmap: Bitmap, target: File): Boolean = try {
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    } catch (e: Exception) {
        false
    }

    fun delete(file: File) {
        try {
            file.delete()
        } catch (e: Exception) {
        }
    }
}

/** Procura a capa de um álbum na internet (iTunes), pelo nome do álbum e do artista. */
object CoverDownloader {
    fun find(artist: String, album: String): Bitmap? {
        return try {
            val term = URLEncoder.encode("$artist $album".trim(), "UTF-8")
            val json = String(
                httpGet("https://itunes.apple.com/search?term=$term&media=music&entity=album&limit=10"),
                Charsets.UTF_8,
            )
            val results = JSONObject(json).optJSONArray("results") ?: return null
            val wanted = SortKey.norm(album)
            var chosen: String? = null
            for (i in 0 until results.length()) {
                val o = results.getJSONObject(i)
                val name = SortKey.norm(o.optString("collectionName"))
                val art = o.optString("artworkUrl100")
                // Só aceita se o nome do álbum bater, para não pôr uma capa errada.
                if (art.isNotEmpty() && name.contains(wanted)) {
                    chosen = art
                    break
                }
            }
            val url = (chosen ?: return null).replace("100x100bb", "1000x1000bb")
            val bytes = httpGet(url)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGet(address: String): ByteArray {
        val conn = URL(address).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "MeuPlayer/0.6")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
