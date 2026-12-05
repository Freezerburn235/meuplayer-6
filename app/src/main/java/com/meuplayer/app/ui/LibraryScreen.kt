@file:OptIn(ExperimentalFoundationApi::class)

package com.meuplayer.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.Album
import com.meuplayer.app.Artist
import com.meuplayer.app.Group
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import com.meuplayer.app.SortKey
import com.meuplayer.app.Track
import kotlinx.coroutines.launch

private val tabs = listOf("INÍCIO", "PLAYLISTS", "ARTISTAS", "ÁLBUNS", "FAIXAS", "FAVORITOS", "GÊNEROS", "ANOS")

/**
 * Guarda a aba atual, a posição de cada lista e a busca da Biblioteca.
 * Fica "de fora" da tela para sobreviver quando você abre um álbum ou um artista e volta.
 */
class LibraryState(
    val pager: PagerState,
    val home: LazyListState,
    val albums: LazyGridState,
    val artists: LazyGridState,
    val tracks: LazyListState,
    val years: LazyListState,
    val genres: LazyListState,
    val playlists: LazyListState,
    val favorites: LazyListState,
) {
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
}

@Composable
fun rememberLibraryState(): LibraryState {
    val pager = rememberPagerState(pageCount = { tabs.size })
    val home = rememberLazyListState()
    val albums = rememberLazyGridState()
    val artists = rememberLazyGridState()
    val tracks = rememberLazyListState()
    val years = rememberLazyListState()
    val genres = rememberLazyListState()
    val playlists = rememberLazyListState()
    val favorites = rememberLazyListState()
    return remember { LibraryState(pager, home, albums, artists, tracks, years, genres, playlists, favorites) }
}

/** Página "Biblioteca": abas deslizantes com álbuns, artistas, faixas, anos, gêneros, playlists e favoritos. */
@Composable
fun LibraryPage(vm: MusicViewModel, state: LibraryState) {
    val actions = LocalActions.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val q = remember(state.query) { normalize(state.query) }
    val lib = vm.library

    val albums = remember(lib, q) {
        if (q.isEmpty()) lib.albums
        else lib.albums.filter { normalize(it.title).contains(q) || normalize(it.artist).contains(q) }
    }
    val artists = remember(lib, q) {
        if (q.isEmpty()) lib.artists else lib.artists.filter { normalize(it.name).contains(q) }
    }
    val tracks = remember(lib, q) {
        if (q.isEmpty()) lib.tracks
        else lib.tracks.filter {
            normalize(it.title).contains(q) || normalize(it.artist).contains(q) ||
                normalize(it.album).contains(q)
        }
    }
    val years = remember(lib, q) {
        if (q.isEmpty()) lib.years else lib.years.filter { normalize(it.name).contains(q) }
    }
    val genres = remember(lib, q) {
        if (q.isEmpty()) lib.genres else lib.genres.filter { normalize(it.name).contains(q) }
    }
    val favoriteTracks = remember(lib, vm.favorites) {
        lib.tracks.filter { it.fileKey in vm.favorites }
    }

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = state.pager.currentPage,
            containerColor = palette.bar,
            contentColor = Color.White,
            edgePadding = 8.dp,
            divider = {},
        ) {
            tabs.forEachIndexed { i, title ->
                val selected = state.pager.currentPage == i
                Tab(
                    selected = selected,
                    onClick = { scope.launch { state.pager.animateScrollToPage(i) } },
                    text = {
                        Text(
                            title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (selected) Color.White else Muted,
                        )
                    },
                )
            }
        }

        if (vm.loaded && lib.tracks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                Text(
                    "Nenhuma música nas pastas escolhidas.\nToque nos três pontinhos lá em cima e escolha \"Pastas de música\".",
                    color = Muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            HorizontalPager(state = state.pager, modifier = Modifier.fillMaxSize()) { page ->
                Box(Modifier.fillMaxSize()) {
                    when (page) {
                        0 -> HomePage(vm, state.home)
                        1 -> PlaylistsPage(vm, state.playlists)
                        2 -> {
                            ArtistsGrid(artists, state.artists)
                            GridFastScroller(state.artists) { i ->
                                artists.getOrNull(i)?.let { SortKey.letter(it.name) } ?: ""
                            }
                        }
                        3 -> {
                            AlbumsGrid(albums, state.albums)
                            GridFastScroller(state.albums) { i ->
                                albums.getOrNull(i)?.let { SortKey.letter(it.title) } ?: ""
                            }
                        }
                        4 -> {
                            TracksList(vm, tracks, state.tracks)
                            // O item 0 é o botão de aleatório, por isso o "-1".
                            ListFastScroller(state.tracks) { i ->
                                tracks.getOrNull(i - 1)?.let { SortKey.letter(it.title) } ?: ""
                            }
                        }
                        5 -> FavoritesPage(vm, favoriteTracks, state.favorites)
                        6 -> GroupStrips(vm, genres, "genero", state.genres)
                        else -> GroupStrips(vm, years, "ano", state.years)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsGrid(albums: List<Album>, gridState: LazyGridState) {
    val actions = LocalActions.current
    val haptic = LocalHapticFeedback.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(2.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .combinedClickable(
                        onClick = { actions.openAlbum(album.id) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            actions.albumMenu(album)
                        },
                    ),
            ) {
                AlbumArt(album, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))),
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text(
                        album.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistsGrid(artists: List<Artist>, gridState: LazyGridState) {
    val actions = LocalActions.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(6.dp),
    ) {
        items(artists, key = { it.key }) { artist ->
            Column(
                Modifier
                    .background(Color(0xFF3A1160))
                    .clickable { actions.openArtist(artist.name) },
            ) {
                ArtistImage(artist, Modifier.fillMaxWidth().aspectRatio(1f))
                Column(Modifier.padding(10.dp)) {
                    Text(
                        artist.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        pluralFaixas(artist.tracks.size) + " " + pluralAlbuns(artist.albums.size),
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShuffleRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_shuffle_on, Modifier.size(26.dp))
        Spacer(Modifier.width(20.dp))
        Text(
            "REPRODUÇÃO ALEATÓRIA",
            color = Color.White,
            fontSize = 15.sp,
            letterSpacing = 1.sp,
        )
    }
}

/** Aba Faixas: sem o número de plays (isso fica na página Mais ouvidas). */
@Composable
private fun TracksList(vm: MusicViewModel, tracks: List<Track>, listState: LazyListState) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item { ShuffleRow { vm.playShuffled(tracks) } }
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                current = vm.currentTrackId == track.id,
                onClick = { vm.play(tracks, index) },
            )
        }
    }
}

@Composable
private fun FavoritesPage(vm: MusicViewModel, tracks: List<Track>, listState: LazyListState) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text(
                "Nenhuma música favorita ainda.\nToque no coração na tela da música tocando.",
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item { ShuffleRow { vm.playShuffled(tracks) } }
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                current = vm.currentTrackId == track.id,
                onClick = { vm.play(tracks, index) },
                plays = vm.yearPlays(track),
            )
        }
    }
}

/**
 * Anos e gêneros: cada grupo é uma faixa com até 5 capas de álbuns lado a lado e o nome por cima.
 * Com poucos álbuns, as capas esticam para ocupar a faixa toda. Tocar abre as músicas do grupo.
 */
@Composable
private fun GroupStrips(vm: MusicViewModel, groups: List<Group>, kind: String, listState: LazyListState) {
    val actions = LocalActions.current
    if (groups.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text("Nada por aqui.", color = Muted, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        items(groups, key = { it.name }) { g ->
            val albums = remember(g, vm.library) {
                g.tracks.mapNotNull { vm.library.albumOf(it) }.distinctBy { it.key }.take(5)
            }
            Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(5f)
                    .clickable { actions.openGroup(kind, g.name) },
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    albums.forEach { AlbumArt(it, Modifier.weight(1f).fillMaxHeight()) }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                        .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                ) {
                    Text(
                        g.name,
                        color = Color.White,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(1.dp))
            }
        }
    }
}

@Composable
private fun PlaylistsPage(vm: MusicViewModel, listState: LazyListState) {
    val actions = LocalActions.current
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }

    if (creating) {
        NameDialog(
            title = "Nova playlist",
            onConfirm = { name ->
                if (name.isNotBlank()) vm.createPlaylist(name, emptyList())
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
    val toDelete = deleting
    if (toDelete != null) {
        ConfirmDialog(
            title = "Excluir playlist?",
            text = "A playlist \"$toDelete\" será apagada. As músicas continuam no celular.",
            confirmLabel = "Excluir",
            onConfirm = {
                vm.deletePlaylist(toDelete)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { creating = true }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ic_add, Modifier.size(26.dp))
                Spacer(Modifier.width(20.dp))
                Text("NOVA PLAYLIST", color = Color.White, fontSize = 15.sp, letterSpacing = 1.sp)
            }
        }
        items(vm.playlists, key = { it.name }) { p ->
            val count = p.keys.count { vm.library.trackByFileKey.containsKey(it) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { actions.openPlaylist(p.name) },
                        onLongClick = { deleting = p.name },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(p.name, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pluralFaixas(count), color = Muted, fontSize = 14.sp)
            }
        }
        if (vm.playlists.isEmpty()) {
            item {
                Text(
                    "Nenhuma playlist ainda. Segure uma música e escolha \"Adicionar à Playlist\".",
                    color = Muted,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}
