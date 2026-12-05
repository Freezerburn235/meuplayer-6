package com.meuplayer.app

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Carrega as capas e calcula as cores de cada uma. A ordem de busca é:
 * capa que VOCÊ escolheu -> miniatura do Android -> imagem embutida (Android) -> leitor ID3 próprio.
 */
object ArtLoader {
    private const val DEFAULT_TINT = 0xFF3B1A55.toInt()

    private val cache = object : LruCache<Long, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt(),
    ) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount
    }
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val colors = ConcurrentHashMap<Long, Int>()

    /** Motivo da falha ao carregar a capa de cada música (para diagnóstico). */
    val debug = ConcurrentHashMap<Long, String>()

    /** Sobe quando alguma capa muda (capa nova, foto de artista), para as telas recarregarem. */
    var revision by mutableIntStateOf(0)
        private set

    fun invalidateAll() {
        cache.evictAll()
        failed.clear()
        colors.clear()
        vivid.clear()
        debug.clear()
        revision += 1
    }

    fun trackUri(id: Long): Uri =
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    private fun key(id: Long, large: Boolean) = if (large) -id - 1 else id

    fun cached(id: Long, large: Boolean): Bitmap? = cache.get(key(id, large))

    /**
     * Carrega a capa de [id]. Se você definiu uma capa para o álbum ([albumKey]), ela vale.
     * Se a música não tiver imagem, tenta as músicas [alternates] (outras faixas do álbum)
     * e, por fim, o cache de capas do Android para [albumId].
     */
    suspend fun load(
        context: Context,
        id: Long,
        large: Boolean = false,
        albumId: Long? = null,
        alternates: List<Long> = emptyList(),
        albumKey: String? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val k = key(id, large)
        cache.get(k)?.let { return@withContext it }
        val failKey = "$id:${alternates.size}:${albumId != null}"
        if (failed.contains(failKey)) return@withContext null

        val side = if (large) 900 else 360

        if (albumKey != null) {
            val custom = CoverStore.albumFile(context, albumKey)
            if (custom.exists()) {
                val b = decodeFile(custom, side)
                if (b != null) {
                    cache.put(k, b)
                    return@withContext b
                }
            }
        }

        val log = StringBuilder()
        var bmp = fetch(context, id, side, log)
        if (bmp == null) {
            for (alt in alternates) {
                bmp = fetch(context, alt, side, null)
                if (bmp != null) break
            }
        }
        if (bmp == null && albumId != null) bmp = legacyAlbumArt(context, albumId, log)

        if (bmp != null) {
            cache.put(k, bmp)
            debug.remove(id)
        } else {
            failed.add(failKey)
            debug[id] = log.toString().trim()
        }
        bmp
    }

    /** Capa direto do arquivo (usada também pela notificação). */
    fun fetch(context: Context, id: Long, side: Int, log: StringBuilder?): Bitmap? {
        val fromSystem: Bitmap? = try {
            context.contentResolver.loadThumbnail(trackUri(id), Size(side, side), null)
        } catch (e: Exception) {
            log?.append("sistema=${e.javaClass.simpleName}; ")
            null
        }
        return fromSystem
            ?: embeddedPicture(context, id, side, log)
            ?: id3Picture(context, id, side, log)
    }

    /** Lê uma imagem salva em arquivo, já reduzida. */
    fun decodeFile(f: File, side: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= side && bounds.outHeight / (sample * 2) >= side) {
                sample *= 2
            }
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) {
            null
        }
    }

    /** Cache de capas de álbum que o próprio Android guarda. */
    private fun legacyAlbumArt(context: Context, albumId: Long, log: StringBuilder?): Bitmap? {
        return try {
            val uri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId,
            )
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp == null) log?.append("cacheAndroid=vazio; ")
            bmp
        } catch (e: Exception) {
            log?.append("cacheAndroid=${e.javaClass.simpleName}; ")
            null
        }
    }

    /** Imagem embutida, pelo leitor do Android. */
    private fun embeddedPicture(context: Context, id: Long, side: Int, log: StringBuilder?): Bitmap? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, trackUri(id))
            val bytes = mmr.embeddedPicture
            if (bytes == null) {
                log?.append("android=sem imagem embutida; ")
                null
            } else {
                decodeBytes(bytes, side, log)
            }
        } catch (e: Exception) {
            log?.append("android=${e.javaClass.simpleName}; ")
            null
        } finally {
            try {
                mmr.release()
            } catch (e: Exception) {
            }
        }
    }

    /** Reserva: leitor ID3 próprio (aceita ID3v2.2, 2.3 e 2.4). */
    private fun id3Picture(context: Context, id: Long, side: Int, log: StringBuilder?): Bitmap? {
        return try {
            val bytes = context.contentResolver.openInputStream(trackUri(id))
                ?.use { CoverReader.readId3Picture(it) }
            if (bytes == null) {
                log?.append("id3=sem imagem; ")
                null
            } else {
                decodeBytes(bytes, side, log)
            }
        } catch (e: Exception) {
            log?.append("id3=${e.javaClass.simpleName}; ")
            null
        }
    }

    private fun decodeBytes(bytes: ByteArray, side: Int, log: StringBuilder?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        log?.append("imagem=${bounds.outMimeType} ${bounds.outWidth}x${bounds.outHeight} ${bytes.size / 1024}KB; ")

        // 1) leitor clássico
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= side && bounds.outHeight / (sample * 2) >= side) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val classic = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (classic != null) return classic

        // 2) leitor novo do Android (aceita mais formatos)
        return try {
            val src = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val longest = maxOf(w, h)
                if (longest > side) {
                    val scale = side.toFloat() / longest
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(1),
                        (h * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        } catch (e: Exception) {
            log?.append("leitorNovo=${e.javaClass.simpleName}; ")
            null
        }
    }

    private fun softwareCopy(bmp: Bitmap): Bitmap =
        if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp

    /** Cor escura extraída da capa, usada no mini player e nas telas. */
    suspend fun colorFor(context: Context, id: Long, albumKey: String? = null): Color? {
        colors[id]?.let { return Color(it) }
        val bmp = load(context, id, false, null, emptyList(), albumKey) ?: return null
        val software = softwareCopy(bmp)
        val c = withContext(Dispatchers.Default) {
            val p = Palette.from(software).maximumColorCount(16).generate()
            p.getDarkMutedColor(p.getMutedColor(p.getDarkVibrantColor(DEFAULT_TINT)))
        }
        colors[id] = c
        return Color(c)
    }

    /** Até 5 cores marcantes da imagem (para enfeitar a página do artista). */
    private val vivid = ConcurrentHashMap<Long, Int>()

    /**
     * Cor viva e sólida tirada da capa, para o fundo do player. A saturação e o brilho são
     * ajustados para o texto branco continuar legível.
     */
    suspend fun vividColorFor(context: Context, id: Long, albumKey: String? = null): Color? {
        vivid[id]?.let { return Color(it) }
        val bmp = load(context, id, false, null, emptyList(), albumKey) ?: return null
        val software = softwareCopy(bmp)
        val c = withContext(Dispatchers.Default) {
            val p = Palette.from(software).maximumColorCount(24).generate()
            val base = p.getVibrantColor(
                p.getMutedColor(p.getDominantColor(DEFAULT_TINT)),
            )
            val hsl = FloatArray(3)
            androidx.core.graphics.ColorUtils.colorToHSL(base, hsl)
            hsl[1] = hsl[1].coerceIn(0.40f, 0.85f)
            hsl[2] = hsl[2].coerceIn(0.34f, 0.50f)
            androidx.core.graphics.ColorUtils.HSLToColor(hsl)
        }
        vivid[id] = c
        return Color(c)
    }

    suspend fun swatches(bitmap: Bitmap): List<Color> = withContext(Dispatchers.Default) {
        val p = Palette.from(softwareCopy(bitmap)).maximumColorCount(16).generate()
        val list = listOfNotNull(
            p.vibrantSwatch,
            p.mutedSwatch,
            p.darkVibrantSwatch,
            p.lightVibrantSwatch,
            p.darkMutedSwatch,
        ).map { Color(it.rgb) }
        if (list.isEmpty()) listOf(Color(DEFAULT_TINT)) else list
    }
}
