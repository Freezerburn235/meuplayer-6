@file:OptIn(ExperimentalFoundationApi::class)

package com.meuplayer.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.ArtLoader
import com.meuplayer.app.CoverStore
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import com.meuplayer.app.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Tela de álbum: capa grande, botão de aleatório e a lista de faixas. */
@Composable
fun DetailScreen(
    vm: MusicViewModel,
    title: String,
    subtitle: String,
    coverTrackId: Long?,
    albumKey: String?,
    tracks: List<Track>,
    onBack: () -> Unit,
    art: @Composable (Modifier) -> Unit,
) {
    val coverInfo by produceState("", coverTrackId) {
        delay(1500)
        value = coverTrackId?.let { ArtLoader.debug[it] } ?: ""
    }
    val tint = rememberArtColor(coverTrackId, albumKey)
    val bg by animateColorAsState(tint, label = "detailBg")

    Box(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    art(Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, bg))),
                    )
                    FloatingActionButton(
                        onClick = { vm.playShuffled(tracks) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                        containerColor = Color(0x99000000),
                        contentColor = Color.White,
                        shape = CircleShape,
                    ) {
                        AppIcon(R.drawable.ic_shuffle_on)
                    }
                }
            }
            item {
                Column {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    )
                    Text(
                        subtitle,
                        color = Color(0xCCFFFFFF),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                    )
                    if (coverInfo.isNotEmpty()) {
                        Text(
                            "Sem capa. Diagnóstico: $coverInfo",
                            color = Color(0x99FFFFFF),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                TrackRow(
                    track = track,
                    current = vm.currentTrackId == track.id,
                    onClick = { vm.play(tracks, index) },
                    index = index + 1,
                    showArt = false,
                    plays = vm.yearPlays(track),
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        BackButton(onBack)
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(8.dp)
            .background(Color(0x55000000), CircleShape),
    ) {
        AppIcon(R.drawable.ic_arrow_back)
    }
}

@Composable
fun AlbumScreen(vm: MusicViewModel, albumId: Long, onBack: () -> Unit) {
    val album = vm.library.albumById[albumId] ?: return
    val minutes = (album.tracks.sumOf { it.durationMs } / 60000).coerceAtLeast(1)
    val yearText = if (album.year > 0) " · ${album.year}" else ""
    DetailScreen(
        vm = vm,
        title = album.title,
        subtitle = "${album.artist} · ${pluralFaixas(album.tracks.size)} · $minutes min$yearText",
        coverTrackId = album.coverTrackId,
        albumKey = album.key,
        tracks = album.tracks,
        onBack = onBack,
        art = { m -> AlbumArt(album, m, large = true) },
    )
}

/** Lista simples de músicas: usada para um ano, um gênero ou uma playlist. */
@Composable
fun TrackListScreen(
    vm: MusicViewModel,
    title: String,
    subtitle: String,
    tracks: List<Track>,
    playlist: String?,
    onBack: () -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxSize().background(palette.bg)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.bar)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { AppIcon(R.drawable.ic_arrow_back) }
            Column(Modifier.padding(start = 8.dp)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitle, color = Muted, fontSize = 13.sp)
            }
        }
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(
                    if (playlist != null) "Playlist vazia. Segure uma música e escolha \"Adicionar à Playlist\"."
                    else "Nenhuma música aqui.",
                    color = Muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.playShuffled(tracks) }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(R.drawable.ic_shuffle_on, Modifier.size(26.dp))
                        Spacer(Modifier.width(20.dp))
                        Text("REPRODUÇÃO ALEATÓRIA", color = Color.White, fontSize = 15.sp, letterSpacing = 1.sp)
                    }
                }
                itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                    TrackRow(
                        track = track,
                        current = vm.currentTrackId == track.id,
                        onClick = { vm.play(tracks, index) },
                        playlist = playlist,
                    )
                }
            }
        }
    }
}

/** Página do artista: foto, texto que você escreve, fundo com as cores da foto, álbuns e faixas. */
@Composable
fun ArtistScreen(vm: MusicViewModel, name: String, onPickPhoto: (String) -> Unit, onBack: () -> Unit) {
    val artist = vm.library.artistByName[name] ?: return
    val context = LocalContext.current
    val actions = LocalActions.current
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf(false) }

    val photo by produceState<Bitmap?>(null, artist.key, ArtLoader.revision) {
        value = withContext(Dispatchers.IO) {
            val f = CoverStore.artistFile(context, artist.key)
            if (f.exists()) ArtLoader.decodeFile(f, 900) else null
        }
    }
    val swatches by produceState(listOf(DefaultTint), photo, artist.key, ArtLoader.revision) {
        val p = photo
        val firstAlbum = artist.albums.firstOrNull()
        val bmp: Bitmap? = p ?: firstAlbum?.let {
            ArtLoader.load(
                context,
                it.coverTrackId,
                false,
                it.tracks.first().albumId,
                albumAlternates(it, it.coverTrackId),
                it.key,
            )
        }
        value = if (bmp != null) ArtLoader.swatches(bmp) else listOf(DefaultTint)
    }
    val base = swatches.first()
    val dark = lerp(base, Color.Black, 0.72f)
    val bio = vm.bios[artist.key].orEmpty()

    if (editing) {
        NameDialog(
            title = "Sobre ${artist.name}",
            initial = bio,
            singleLine = false,
            extraButton = "Trocar foto" to {
                editing = false
                onPickPhoto(artist.key)
            },
            onConfirm = {
                vm.setBio(artist.key, it)
                editing = false
            },
            onDismiss = { editing = false },
        )
    }

    Box(Modifier.fillMaxSize().background(dark)) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    Canvas(Modifier.matchParentSize()) {
                        val cs = swatches
                        val n = cs.size
                        drawRect(Brush.verticalGradient(listOf(lerp(cs[0], Color.Black, 0.35f), dark)))
                        drawCircle(
                            cs[0].copy(alpha = 0.55f),
                            radius = size.width * 0.55f,
                            center = Offset(size.width * 0.05f, size.height * 0.12f),
                        )
                        drawCircle(
                            cs[1 % n].copy(alpha = 0.45f),
                            radius = size.width * 0.45f,
                            center = Offset(size.width * 0.98f, size.height * 0.35f),
                        )
                        drawCircle(
                            cs[2 % n].copy(alpha = 0.40f),
                            radius = size.width * 0.32f,
                            center = Offset(size.width * 0.55f, size.height * 0.92f),
                        )
                        drawCircle(
                            Color.White.copy(alpha = 0.18f),
                            radius = size.width * 0.18f,
                            center = Offset(size.width * 0.85f, size.height * 0.08f),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                        drawCircle(
                            Color.White.copy(alpha = 0.12f),
                            radius = size.width * 0.10f,
                            center = Offset(size.width * 0.12f, size.height * 0.62f),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 56.dp, bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(190.dp)) {
                            ArtistImage(artist, Modifier.fillMaxSize().clip(CircleShape))
                            IconButton(
                                onClick = { editing = true },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(40.dp)
                                    .background(Color(0xCC000000), CircleShape),
                            ) {
                                AppIcon(R.drawable.ic_edit, Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            artist.name,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        Text(
                            pluralFaixas(artist.tracks.size) + " · " + pluralAlbuns(artist.albums.size),
                            color = Color(0xCCFFFFFF),
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            bio.ifBlank { "Toque no lápis para escrever sobre o artista." },
                            color = if (bio.isBlank()) Color(0x99FFFFFF) else Color(0xE6FFFFFF),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editing = true }
                                .padding(horizontal = 28.dp, vertical = 14.dp),
                        )
                    }
                }
            }

            if (artist.albums.isNotEmpty()) {
                item {
                    Column {
                        Text(
                            "ÁLBUNS",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                        )
                        LazyRow(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                        ) {
                            items(artist.albums, key = { it.id }) { alb ->
                                Column(
                                    Modifier
                                        .width(120.dp)
                                        .combinedClickable(
                                            onClick = { actions.openAlbum(alb.id) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                actions.albumMenu(alb)
                                            },
                                        ),
                                ) {
                                    AlbumArt(alb, Modifier.size(120.dp))
                                    Text(
                                        alb.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "FAIXAS",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.playShuffled(artist.tracks) }) {
                        AppIcon(R.drawable.ic_shuffle_on, Modifier.size(24.dp))
                    }
                }
            }
            itemsIndexed(artist.tracks, key = { _, t -> t.id }) { index, track ->
                TrackRow(
                    track = track,
                    current = vm.currentTrackId == track.id,
                    onClick = { vm.play(artist.tracks, index) },
                    plays = vm.yearPlays(track),
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        BackButton(onBack)
    }
}
