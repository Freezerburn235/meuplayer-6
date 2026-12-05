@file:OptIn(ExperimentalFoundationApi::class)

package com.meuplayer.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.Album
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import com.meuplayer.app.Track
import java.util.Calendar

private const val NO_GENRE_NAME = "Sem gênero"

private fun formatSpan(ms: Long): String {
    val totalMin = ms / 60_000L
    val days = totalMin / (60 * 24)
    val hours = (totalMin / 60) % 24
    val minutes = totalMin % 60
    return when {
        days > 0 -> "${days}d ${hours}h ${minutes}m"
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

/**
 * Página Início: artistas e álbuns populares, adições recentes, favoritos, mais reproduzidas,
 * reproduções recentes, mais tocadas do mês e os números da biblioteca.
 * Seções sem nada para mostrar ficam escondidas até o histórico ter conteúdo.
 */
@Composable
fun HomePage(vm: MusicViewModel, listState: LazyListState) {
    val lib = vm.library
    val counts = vm.counts

    val popularArtists = remember(lib, counts) {
        lib.artists
            .map { a -> a to a.tracks.sumOf { counts.year[it.fileKey] ?: 0 } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(3)
            .map { it.first }
    }
    val popularAlbums = remember(lib, counts) {
        lib.albums
            .map { a -> a to a.tracks.sumOf { counts.year[it.fileKey] ?: 0 } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(5)
            .map { it.first }
    }
    val recentAlbums = remember(lib) {
        lib.albums.sortedByDescending { a -> a.tracks.maxOf { it.dateAdded } }.take(6)
    }
    val favoriteTracks = remember(lib, vm.favorites, counts) {
        lib.tracks
            .filter { it.fileKey in vm.favorites }
            .sortedByDescending { counts.year[it.fileKey] ?: 0 }
    }
    val topYear = remember(lib, counts) { rankedBy(lib.tracks, counts.year) }
    val topMonth = remember(lib, counts) { rankedBy(lib.tracks, counts.month) }
    val recentTracks = remember(lib, vm.recent) { vm.recent.mapNotNull { lib.trackByFileKey[it] } }

    val neverPlayed = remember(lib, counts) {
        lib.tracks.count { (counts.total[it.fileKey] ?: 0) == 0 }
    }
    val monthPlays = remember(counts) { counts.month.values.sum() }
    val genreCount = remember(lib) { lib.genres.count { it.name != NO_GENRE_NAME } }
    val times = remember(vm.plays, lib) {
        val cal = Calendar.getInstance()
        val nowYear = cal.get(Calendar.YEAR)
        val nowMonth = cal.get(Calendar.MONTH)
        var month = 0L
        var total = 0L
        for (p in vm.plays) {
            val t = lib.trackByFileKey[p.key] ?: continue
            total += t.durationMs
            cal.timeInMillis = p.time
            if (cal.get(Calendar.YEAR) == nowYear && cal.get(Calendar.MONTH) == nowMonth) {
                month += t.durationMs
            }
        }
        month to total
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        if (popularArtists.isNotEmpty()) {
            item { SectionTitle("Artistas populares") }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val actions = LocalActions.current
                    popularArtists.forEach { artist ->
                        Column(
                            Modifier
                                .width(104.dp)
                                .clickable { actions.openArtist(artist.name) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ArtistImage(artist, Modifier.size(92.dp).clip(CircleShape))
                            Text(
                                artist.name,
                                color = Color.White,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (popularAlbums.isNotEmpty()) {
            item { SectionTitle("Álbuns populares") }
            item {
                if (popularAlbums.size == 5) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AlbumCell(popularAlbums[0], 76.dp, Modifier.weight(1f))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                AlbumCell(popularAlbums[1], 36.dp, Modifier.weight(1f))
                                AlbumCell(popularAlbums[2], 36.dp, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                AlbumCell(popularAlbums[3], 36.dp, Modifier.weight(1f))
                                AlbumCell(popularAlbums[4], 36.dp, Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    AlbumRows(popularAlbums)
                }
            }
        }

        if (recentAlbums.isNotEmpty()) {
            item { SectionTitle("Adições recentes") }
            item { AlbumRows(recentAlbums) }
        }

        if (favoriteTracks.isNotEmpty()) {
            item { SectionTitle("Favoritos") }
            item { TrackShelf(vm, favoriteTracks) }
        }
        if (topYear.isNotEmpty()) {
            item { SectionTitle("Mais reproduzidas") }
            item { TrackShelf(vm, topYear) }
        }
        if (recentTracks.isNotEmpty()) {
            item { SectionTitle("Reproduções recentes") }
            item { TrackShelf(vm, recentTracks) }
        }
        if (topMonth.isNotEmpty()) {
            item { SectionTitle("Mais tocadas neste mês") }
            item { TrackShelf(vm, topMonth) }
        }

        item { Spacer(Modifier.height(20.dp)) }
        item {
            val palette = LocalPalette.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .background(palette.bar.copy(alpha = 0.6f))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StatPair(lib.tracks.size, "Faixas", lib.artists.size, "Artistas")
                StatPair(neverPlayed, "Nunca reproduzidas", lib.albums.size, "Álbuns")
                StatPair(vm.plays.size, "Tocadas desde sempre", genreCount, "Gêneros")
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(monthPlays.toString(), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("FAIXAS TOCADAS NESTE MÊS", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            val palette = LocalPalette.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .background(palette.bar.copy(alpha = 0.6f))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatSpan(times.first), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("TEMPO DE REPRODUÇÃO NESTE MÊS", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatSpan(times.second), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("TEMPO TOTAL DE REPRODUÇÃO", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            val palette = LocalPalette.current
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .background(palette.bar.copy(alpha = 0.6f))
                    .clickable { vm.loadLibrary() }
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("ATUALIZAR", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** As músicas com play no período, da mais para a menos tocada. */
private fun rankedBy(tracks: List<Track>, map: Map<String, Int>): List<Track> =
    tracks
        .mapNotNull { t -> map[t.fileKey]?.takeIf { it > 0 }?.let { n -> t to n } }
        .sortedByDescending { it.second }
        .map { it.first }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        color = Color.White,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp),
    )
}

@Composable
private fun StatPair(aNumber: Int, aLabel: String, bNumber: Int, bLabel: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(aNumber.toString(), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(aLabel.uppercase(), color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(bNumber.toString(), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(bLabel.uppercase(), color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Capa de álbum com a barra colorida do nome embaixo. */
@Composable
private fun AlbumCell(album: Album, barHeight: Dp, modifier: Modifier = Modifier) {
    val actions = LocalActions.current
    val haptic = LocalHapticFeedback.current
    val tint = lerp(rememberArtColor(album.coverTrackId, album.key), Color.White, 0.25f)
    Column(
        modifier.combinedClickable(
            onClick = { actions.openAlbum(album.id) },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                actions.albumMenu(album)
            },
        ),
    ) {
        AlbumArt(album, Modifier.fillMaxWidth().aspectRatio(1f))
        Box(
            Modifier.fillMaxWidth().height(barHeight).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                album.title,
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** Álbuns em linhas de 3. */
@Composable
private fun AlbumRows(albums: List<Album>) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        albums.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { AlbumCell(it, 40.dp, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Quatro capas de músicas e os botões Reproduzir / Reprodução aleatória. */
@Composable
private fun TrackShelf(vm: MusicViewModel, tracks: List<Track>) {
    val actions = LocalActions.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalPalette.current
    val shown = tracks.take(4)
    Column {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        shown.forEachIndexed { i, track ->
            val tint = lerp(rememberArtColor(track.id, track.albumKey), Color.White, 0.25f)
            Column(
                Modifier
                    .weight(1f)
                    .combinedClickable(
                        onClick = { vm.play(tracks, i) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            actions.trackMenu(track, null)
                        },
                    ),
            ) {
                ArtImage(
                    track.id,
                    Modifier.fillMaxWidth().aspectRatio(1f),
                    albumId = track.albumId,
                    albumKey = track.albumKey,
                )
                Box(
                    Modifier.fillMaxWidth().height(36.dp).background(tint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        track.title,
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 3.dp),
                    )
                }
            }
        }
        repeat(4 - shown.size) { Spacer(Modifier.weight(1f)) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp, vertical = 6.dp)
            .background(palette.bar.copy(alpha = 0.6f)),
    ) {
        Row(
            Modifier.weight(1f).clickable { vm.play(tracks, 0) }.padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ic_play, Modifier.size(20.dp), tint = Muted)
            Spacer(Modifier.width(10.dp))
            Text("REPRODUZIR", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Row(
            Modifier.weight(1f).clickable { vm.playShuffled(tracks) }.padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.ic_shuffle_on, Modifier.size(20.dp), tint = Muted)
            Spacer(Modifier.width(10.dp))
            Text("ALEATÓRIA", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
    }
}
