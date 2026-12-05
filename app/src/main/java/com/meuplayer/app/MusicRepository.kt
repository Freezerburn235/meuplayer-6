package com.meuplayer.app

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MusicRepository {

    private const val NO_GENRE = "Sem gênero"

    /** Lê TODAS as músicas do celular. A filtragem por pasta é feita depois. */
    suspend fun scan(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        if (Build.VERSION.SDK_INT >= 30) {
            projection.add(MediaStore.Audio.Media.GENRE)
            projection.add(MediaStore.Audio.Media.ALBUM_ARTIST)
        }

        val list = ArrayList<Track>()
        context.contentResolver.query(
            collection,
            projection.toTypedArray(),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iDuration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val iPath = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iGenre = if (Build.VERSION.SDK_INT >= 30) {
                c.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else {
                -1
            }
            val iAlbumArtist = if (Build.VERSION.SDK_INT >= 30) {
                c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else {
                -1
            }

            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val folder = normalizeFolder(c.getString(iPath))
                val artist = clean(c.getString(iArtist), "Artista desconhecido")
                val album = clean(c.getString(iAlbum), "Álbum desconhecido")
                val albumArtist = if (iAlbumArtist >= 0) clean(c.getString(iAlbumArtist), "") else ""
                list.add(
                    Track(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = clean(c.getString(iTitle), "Sem título"),
                        artist = artist,
                        album = album,
                        albumId = c.getLong(iAlbumId),
                        trackNumber = c.getInt(iTrack) % 1000,
                        durationMs = c.getLong(iDuration),
                        year = c.getInt(iYear),
                        genre = if (iGenre >= 0) c.getString(iGenre) else null,
                        dateAdded = c.getLong(iAdded),
                        folder = folder,
                        fileKey = folder + (c.getString(iName) ?: id.toString()),
                        albumArtist = albumArtist,
                        albumKey = SortKey.norm(album) + "|" + SortKey.norm(albumArtist.ifBlank { artist }),
                    ),
                )
            }
        }
        // O Android devolve 0 quando o "ano" não é um ano de verdade (ex.: 330 = 3:30).
        // Nesses casos o app lê o campo direto da tag ID3 do arquivo.
        for (i in list.indices) {
            val t = list[i]
            if (t.year > 0) continue
            val y = try {
                context.contentResolver.openInputStream(t.uri)?.use { CoverReader.readId3Year(it) } ?: 0
            } catch (e: Exception) {
                0
            }
            if (y > 0) list[i] = t.copy(year = y)
        }
        list
    }

    /** Descobre o identificador estável (pasta + nome do arquivo) de uma música pelo id. */
    fun fileKeyFor(context: Context, id: Long): String? {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        val projection = arrayOf(
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                normalizeFolder(c.getString(0)) + (c.getString(1) ?: id.toString())
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun normalizeFolder(path: String?): String {
        val p = path?.trim().orEmpty()
        return if (p.isEmpty() || p.endsWith("/")) p else "$p/"
    }

    private fun clean(value: String?, fallback: String): String {
        val v = value?.trim()
        return if (v.isNullOrEmpty() || v == MediaStore.UNKNOWN_STRING) fallback else v
    }

    /** O nome mais usado entre as variações (ex.: "TakaB" ganha de "Takab"). */
    private fun commonName(names: List<String>): String =
        names.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: names.first()

    fun build(tracks: List<Track>): Library {
        val sortedTracks = tracks.sortedBy { SortKey.sortable(it.title) }

        // Álbuns: agrupados pelo NOME (sem diferenciar maiúscula/acento/espaço) + artista do álbum.
        val usedIds = HashSet<Long>()
        val albums = tracks.groupBy { it.albumKey }.map { (key, ts) ->
            val ordered = ts.sortedWith(
                compareBy<Track> { it.trackNumber }.thenBy { SortKey.sortable(it.title) },
            )
            val artistKeys = ordered.map { SortKey.norm(it.artist) }.distinct()
            val tagged = ordered.map { it.albumArtist }.firstOrNull { it.isNotBlank() }
            val shownArtist = tagged
                ?: if (artistKeys.size == 1) commonName(ordered.map { it.artist }) else "Vários artistas"
            val years = ordered.map { it.year }.filter { it > 0 }
            val year = years.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0
            var id = key.hashCode().toLong()
            while (!usedIds.add(id)) id++
            Album(
                key = key,
                id = id,
                title = commonName(ordered.map { it.album }),
                artist = shownArtist,
                year = year,
                tracks = ordered,
            )
        }.sortedBy { SortKey.sortable(it.title) }

        // Artistas: "Takab", "TakaB" e "TakaB " viram a mesma pessoa.
        val artists = tracks.groupBy { SortKey.norm(it.artist) }.map { (key, ts) ->
            val albs = albums.filter { a -> a.tracks.any { SortKey.norm(it.artist) == key } }
            val ordered = ts.sortedWith(
                compareBy<Track> { SortKey.sortable(it.album) }
                    .thenBy { it.trackNumber }
                    .thenBy { SortKey.sortable(it.title) },
            )
            Artist(key = key, name = commonName(ts.map { it.artist }), albums = albs, tracks = ordered)
        }.sortedBy { SortKey.sortable(it.name) }

        // Anos (no seu caso, a categoria de duração: 330 = 3:30), do maior para o menor; "Sem ano" no fim.
        val years = tracks.groupBy { it.year }
            .toList()
            .sortedWith(compareBy<Pair<Int, List<Track>>> { if (it.first > 0) 0 else 1 }.thenByDescending { it.first })
            .map { (y, ts) ->
                Group(
                    name = if (y > 0) y.toString() else "Sem ano",
                    tracks = ts.sortedBy { SortKey.sortable(it.title) },
                )
            }

        // Gêneros (no seu caso, o idioma).
        val genres = tracks.groupBy { SortKey.norm(it.genre.orEmpty()) }
            .map { (key, ts) ->
                Group(
                    name = if (key.isEmpty()) NO_GENRE else commonName(ts.mapNotNull { it.genre?.trim() }),
                    tracks = ts.sortedBy { SortKey.sortable(it.title) },
                )
            }
            .sortedWith(
                compareBy<Group> { if (it.name == NO_GENRE) 1 else 0 }
                    .thenBy { SortKey.sortable(it.name) },
            )

        return Library(sortedTracks, albums, artists, years, genres)
    }
}
