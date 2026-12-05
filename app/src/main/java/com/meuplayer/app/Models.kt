package com.meuplayer.app

import android.net.Uri

data class Track(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val trackNumber: Int,
    val durationMs: Long,
    /** Campo "ano" do arquivo. Você usa como categoria de duração (ex.: 330 = 3:30). */
    val year: Int,
    val genre: String?,
    val dateAdded: Long,
    /** Pasta do arquivo, relativa ao armazenamento (ex.: "Música/"). */
    val folder: String,
    /** Identificador estável da música (pasta + nome do arquivo). É com ele que o histórico é guardado. */
    val fileKey: String,
    /** Tag "artista do álbum" (pode estar vazia). */
    val albumArtist: String,
    /** Álbum + artista do álbum, sem maiúsculas/acentos/espaços: músicas com a mesma chave ficam juntas. */
    val albumKey: String,
)

data class Album(
    val key: String,
    val id: Long,
    val title: String,
    val artist: String,
    /** Ano do álbum (no seu caso, a categoria de duração). 0 = sem ano. */
    val year: Int,
    val tracks: List<Track>,
) {
    val coverTrackId: Long get() = tracks.first().id
}

data class Artist(
    val key: String,
    val name: String,
    val albums: List<Album>,
    val tracks: List<Track>,
)

/** Grupo de músicas (um ano/categoria ou um gênero). */
data class Group(
    val name: String,
    val tracks: List<Track>,
)

data class Playlist(
    val name: String,
    /** Identificadores (fileKey) das músicas. */
    val keys: List<String>,
)

class Library(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val years: List<Group>,
    val genres: List<Group>,
) {
    val trackById: Map<Long, Track> = tracks.associateBy { it.id }
    val trackByFileKey: Map<String, Track> = tracks.associateBy { it.fileKey }
    val albumById: Map<Long, Album> = albums.associateBy { it.id }
    val albumByKey: Map<String, Album> = albums.associateBy { it.key }
    val artistByName: Map<String, Artist> = artists.associateBy { it.name }
    val artistByKey: Map<String, Artist> = artists.associateBy { it.key }

    fun artistOf(t: Track): Artist? = artistByKey[SortKey.norm(t.artist)]

    fun albumOf(t: Track): Album? = albumByKey[t.albumKey]

    companion object {
        val Empty = Library(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}
