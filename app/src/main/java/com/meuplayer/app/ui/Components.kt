@file:OptIn(ExperimentalFoundationApi::class)

package com.meuplayer.app.ui

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.Album
import com.meuplayer.app.ArtLoader
import com.meuplayer.app.Artist
import com.meuplayer.app.CoverStore
import com.meuplayer.app.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

private val accentRegex = Regex("\\p{M}+")

/** Minúsculas e sem acento, para a busca. */
fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(accentRegex, "")
        .lowercase(Locale.ROOT)
        .trim()

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

fun pluralFaixas(n: Int): String = if (n == 1) "1 faixa" else "$n faixas"

fun pluralAlbuns(n: Int): String = if (n == 1) "1 álbum" else "$n álbuns"

@Composable
fun AppIcon(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Icon(painter = painterResource(id), contentDescription = null, modifier = modifier, tint = tint)
}

/** Capa da música (você pode ter definido uma capa para o álbum: [albumKey]). */
@Composable
fun ArtImage(
    trackId: Long?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    albumId: Long? = null,
    alternates: List<Long> = emptyList(),
    albumKey: String? = null,
) {
    val context = LocalContext.current
    val revision = ArtLoader.revision
    val bitmap by produceState<Bitmap?>(
        initialValue = trackId?.let { ArtLoader.cached(it, large) },
        trackId,
        large,
        albumId,
        alternates,
        albumKey,
        revision,
    ) {
        value = if (trackId == null) {
            null
        } else {
            ArtLoader.load(context, trackId, large, albumId, alternates, albumKey)
        }
    }
    Box(modifier.background(Color(0xFF3A1A5C))) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Outras músicas do mesmo álbum, usadas como plano B quando a primeira não tem capa. */
fun albumAlternates(album: Album?, exceptId: Long): List<Long> =
    album?.tracks?.map { it.id }?.filter { it != exceptId }?.take(6) ?: emptyList()

/** Capa de um álbum. */
@Composable
fun AlbumArt(album: Album, modifier: Modifier = Modifier, large: Boolean = false) {
    val alternates = remember(album.key) { albumAlternates(album, album.coverTrackId) }
    ArtImage(
        album.coverTrackId,
        modifier,
        large,
        album.tracks.first().albumId,
        alternates,
        album.key,
    )
}

/** Cor escura tirada da capa. */
@Composable
fun rememberArtColor(trackId: Long?, albumKey: String? = null): Color {
    val context = LocalContext.current
    val revision = ArtLoader.revision
    val color by produceState(DefaultTint, trackId, albumKey, revision) {
        value = if (trackId == null) DefaultTint else ArtLoader.colorFor(context, trackId, albumKey) ?: DefaultTint
    }
    return color
}

/** Cor viva e sólida tirada da capa (fundo do player). */
@Composable
fun rememberVividColor(trackId: Long?, albumKey: String? = null): Color {
    val context = LocalContext.current
    val revision = ArtLoader.revision
    val color by produceState(DefaultVivid, trackId, albumKey, revision) {
        value = if (trackId == null) DefaultVivid else ArtLoader.vividColorFor(context, trackId, albumKey) ?: DefaultVivid
    }
    return color
}

/** Foto do artista: a que você escolheu ou, se não houver, o mosaico dos álbuns. */
@Composable
fun ArtistImage(artist: Artist, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val revision = ArtLoader.revision
    val photo by produceState<Bitmap?>(null, artist.key, revision) {
        value = withContext(Dispatchers.IO) {
            val f = CoverStore.artistFile(context, artist.key)
            if (f.exists()) ArtLoader.decodeFile(f, 600) else null
        }
    }
    val p = photo
    if (p != null) {
        Image(
            bitmap = p.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        ArtistMosaic(artist, modifier)
    }
}

/** Mosaico 2x2 com os álbuns (se tiver 4 ou mais) ou a capa única. */
@Composable
fun ArtistMosaic(artist: Artist, modifier: Modifier = Modifier) {
    val albums = artist.albums.take(4)
    if (albums.size >= 4) {
        Column(modifier) {
            Row(Modifier.weight(1f)) {
                AlbumArt(albums[0], Modifier.weight(1f).fillMaxHeight())
                AlbumArt(albums[1], Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f)) {
                AlbumArt(albums[2], Modifier.weight(1f).fillMaxHeight())
                AlbumArt(albums[3], Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else if (albums.isNotEmpty()) {
        AlbumArt(albums.first(), modifier)
    } else {
        val t = artist.tracks.firstOrNull()
        ArtImage(t?.id, modifier, albumKey = t?.albumKey)
    }
}

/**
 * Linha de música das listas. Segurar abre o menu da música.
 * [plays] é o total de plays (à direita); [trailing] troca esse texto (ex.: "9/15").
 * [playlist] diz que a lista é uma playlist (o menu ganha "Remover da playlist").
 */
@Composable
fun TrackRow(
    track: Track,
    current: Boolean,
    onClick: () -> Unit,
    index: Int? = null,
    showArt: Boolean = index == null,
    plays: Int? = null,
    trailing: String? = null,
    playlist: String? = null,
) {
    val actions = LocalActions.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    actions.trackMenu(track, playlist)
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                text = index.toString(),
                color = Muted,
                fontSize = 14.sp,
                modifier = Modifier.width(32.dp),
            )
        }
        if (showArt) {
            ArtImage(track.id, Modifier.size(48.dp), albumId = track.albumId, albumKey = track.albumKey)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                color = Muted,
                fontSize = 14.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val right = trailing ?: plays?.toString()
        if (right != null) {
            Text(
                text = right,
                color = if (current) Color.White else Muted,
                fontSize = 16.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            )
        }
    }
}
