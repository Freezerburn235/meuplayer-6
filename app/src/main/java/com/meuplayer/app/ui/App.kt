package com.meuplayer.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.meuplayer.app.Album
import com.meuplayer.app.ArtLoader
import com.meuplayer.app.CoverDownloader
import com.meuplayer.app.CoverStore
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import com.meuplayer.app.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private sealed interface Route {
    data class Album(val id: Long) : Route
    data class Artist(val name: String) : Route
    data class Group(val kind: String, val name: String) : Route
    data class Playlist(val name: String) : Route
}

private val audioPermission: String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private val permissionsToAsk: Array<String> = buildList {
    add(audioPermission)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun hasAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED

private val pageTitles = listOf("Biblioteca", "Mais ouvidas", "Discover", "Jogos")

@Composable
fun App(vm: MusicViewModel) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasPermission = hasAudioPermission(context)
        if (hasPermission) vm.loadLibrary()
    }

    LaunchedEffect(Unit) {
        if (hasPermission) vm.loadLibrary() else launcher.launch(permissionsToAsk)
    }

    // Backup (histórico, favoritos e coroadas): salvar e restaurar em arquivo.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            val ok = try {
                context.contentResolver.openOutputStream(uri)?.use { vm.exportBackup(it) }
                true
            } catch (e: Exception) {
                false
            }
            Toast.makeText(
                context,
                if (ok) "Histórico salvo" else "Não consegui salvar o histórico",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val added = try {
                context.contentResolver.openInputStream(uri)?.use { vm.importBackup(it) } ?: 0
            } catch (e: Exception) {
                -1
            }
            Toast.makeText(
                context,
                if (added >= 0) "$added plays restaurados" else "Não consegui ler esse arquivo",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Color.White) {
        if (!hasPermission) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Preciso de acesso às suas músicas para montar a biblioteca.",
                    textAlign = TextAlign.Center,
                    fontSize = 18.sp,
                )
                Spacer(Modifier.padding(12.dp))
                Button(
                    onClick = { launcher.launch(permissionsToAsk) },
                    colors = ButtonDefaults.buttonColors(containerColor = Bar, contentColor = Color.White),
                ) { Text("Permitir acesso") }
            }
            return@Surface
        }

        val scope = rememberCoroutineScope()
        var stack by remember { mutableStateOf(listOf<Route>()) }
        var showFolders by remember { mutableStateOf(false) }
        var showQueue by remember { mutableStateOf(false) }
        var menuTarget by remember { mutableStateOf<MenuTarget?>(null) }
        var playlistTarget by remember { mutableStateOf<List<Track>?>(null) }
        var deleteTarget by remember { mutableStateOf<List<Track>?>(null) }
        var clearDialog by remember { mutableStateOf(false) }
        // Para onde vai a imagem escolhida na galeria: (chave, é foto de artista?)
        var pendingPick by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
        val st = rememberAppState()

        // 0 = player fechado, 1 = player aberto. Acompanha o dedo ao arrastar.
        val openProgress = remember { Animatable(0f) }
        var heightPx by remember { mutableFloatStateOf(1f) }
        val nowOpen by remember { derivedStateOf { openProgress.value > 0f } }

        fun toast(msg: String) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }

        val pickLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            val target = pendingPick
            pendingPick = null
            if (uri != null && target != null) {
                scope.launch {
                    val file = if (target.second) {
                        CoverStore.artistFile(context, target.first)
                    } else {
                        CoverStore.albumFile(context, target.first)
                    }
                    val ok = withContext(Dispatchers.IO) { CoverStore.saveFromUri(context, uri, file) }
                    if (ok) {
                        ArtLoader.invalidateAll()
                        toast("Imagem salva")
                    } else {
                        toast("Não consegui usar essa imagem")
                    }
                }
            }
        }
        fun pickImage(key: String, isArtist: Boolean) {
            pendingPick = key to isArtist
            pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        val deleteLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                vm.loadLibrary()
                toast("Excluído")
            }
        }
        fun startDelete(tracks: List<Track>) {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    val pi = MediaStore.createDeleteRequest(context.contentResolver, tracks.map { it.uri })
                    deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } catch (e: Exception) {
                    toast("Não consegui pedir para excluir")
                }
            } else {
                toast("Excluir precisa do Android 11 ou mais novo")
            }
        }

        fun downloadCover(a: Album) {
            toast("Procurando a capa…")
            scope.launch {
                val artistName = if (a.artist == "Vários artistas") "" else a.artist
                val bmp = withContext(Dispatchers.IO) { CoverDownloader.find(artistName, a.title) }
                if (bmp == null) {
                    toast("Não achei uma capa para esse álbum")
                } else {
                    withContext(Dispatchers.IO) {
                        CoverStore.saveBitmap(bmp, CoverStore.albumFile(context, a.key))
                    }
                    ArtLoader.invalidateAll()
                    toast("Capa atualizada")
                }
            }
        }

        fun share(t: Track) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, t.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(send, "Compartilhar música"))
            } catch (e: Exception) {
                toast("Não consegui compartilhar")
            }
        }

        val actions = remember {
            Actions(
                trackMenu = { t, pl ->
                    menuTarget = MenuTarget(t.title, listOf(t), vm.library.albumOf(t), t, pl)
                },
                albumMenu = { a -> menuTarget = MenuTarget(a.title, a.tracks, a, null) },
                openAlbum = { id -> stack = stack + Route.Album(id) },
                openArtist = { name -> stack = stack + Route.Artist(name) },
                openGroup = { kind, name -> stack = stack + Route.Group(kind, name) },
                openPlaylist = { name -> stack = stack + Route.Playlist(name) },
            )
        }

        val page = st.main.currentPage
        val bg by animateColorAsState(PagePalettes[page].bg, label = "pageBg")
        val bar by animateColorAsState(PagePalettes[page].bar, label = "pageBar")
        val palette = remember(bg, bar) { Palette(bg, bar) }

        // Na primeira vez, abre a escolha de pastas assim que as músicas forem encontradas.
        LaunchedEffect(vm.loaded) {
            if (vm.loaded && !vm.foldersChosen) showFolders = true
        }
        LaunchedEffect(vm.currentTrackId) {
            if (vm.currentTrackId == null) openProgress.snapTo(0f)
        }

        BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }
        BackHandler(enabled = nowOpen) { scope.launch { openProgress.animateTo(0f) } }
        BackHandler(enabled = showQueue) { showQueue = false }
        BackHandler(enabled = showFolders && vm.foldersChosen) { showFolders = false }

        // Arrastar para cima abre o player; arrastar para baixo fecha.
        val dragModifier = Modifier.pointerInput(Unit) {
            var last = 0f
            detectVerticalDragGestures(
                onDragStart = { last = 0f },
                onDragEnd = {
                    scope.launch {
                        val open = if (last < 0f) openProgress.value > 0.2f else openProgress.value > 0.8f
                        openProgress.animateTo(if (open) 1f else 0f)
                    }
                },
                onDragCancel = {
                    scope.launch { openProgress.animateTo(if (openProgress.value > 0.5f) 1f else 0f) }
                },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    last = dy
                    scope.launch {
                        openProgress.snapTo((openProgress.value - dy / heightPx).coerceIn(0f, 1f))
                    }
                },
            )
        }

        CompositionLocalProvider(LocalPalette provides palette, LocalActions provides actions) {
            val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Box(Modifier.fillMaxSize().onSizeChanged { heightPx = it.height.toFloat() }) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.bg)
                        .padding(bottom = BarHeight + navInset),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val route = stack.lastOrNull()
                        if (route == null) {
                            Column(Modifier.fillMaxSize()) {
                                TopBar(
                                    title = pageTitles[page],
                                    palette = palette,
                                    showSearch = page == 0,
                                    st = st,
                                    onFolders = { showFolders = true },
                                    onExport = { exportLauncher.launch("historico-meuplayer.txt") },
                                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                                    onClearHistory = { clearDialog = true },
                                )
                                HorizontalPager(
                                    state = st.main,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ) { p ->
                                    when (p) {
                                        0 -> LibraryPage(vm, st.library)
                                        1 -> RankingPage(vm, st)
                                        2 -> DiscoverPage(vm, st)
                                        else -> GamesPage(vm, st)
                                    }
                                }
                            }
                        } else {
                            val back = { stack = stack.dropLast(1) }
                            when (route) {
                                is Route.Album -> AlbumScreen(vm, route.id, back)
                                is Route.Artist -> ArtistScreen(
                                    vm,
                                    route.name,
                                    onPickPhoto = { key -> pickImage(key, true) },
                                    onBack = back,
                                )
                                is Route.Group -> {
                                    val groups = if (route.kind == "ano") vm.library.years else vm.library.genres
                                    val g = groups.firstOrNull { it.name == route.name }
                                    TrackListScreen(
                                        vm = vm,
                                        title = route.name,
                                        subtitle = pluralFaixas(g?.tracks?.size ?: 0),
                                        tracks = g?.tracks ?: emptyList(),
                                        playlist = null,
                                        onBack = back,
                                    )
                                }
                                is Route.Playlist -> {
                                    val list = vm.playlistTracks(route.name)
                                    TrackListScreen(
                                        vm = vm,
                                        title = route.name,
                                        subtitle = pluralFaixas(list.size),
                                        tracks = list,
                                        playlist = route.name,
                                        onBack = back,
                                    )
                                }
                            }
                        }
                    }
                }

                Box(Modifier.align(Alignment.BottomCenter)) {
                    BottomBar(
                        selected = page,
                        palette = palette,
                        vm = vm,
                        discGestures = dragModifier,
                        onSelect = { i ->
                            stack = emptyList()
                            scope.launch { st.main.animateScrollToPage(i) }
                        },
                        onOpenPlayer = { scope.launch { openProgress.animateTo(1f) } },
                    )
                }

                if (nowOpen && vm.currentTrackId != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, ((1f - openProgress.value) * heightPx).roundToInt()) }
                            .then(dragModifier),
                    ) {
                        NowPlayingScreen(
                            vm = vm,
                            onOpenQueue = { showQueue = true },
                            onClose = { scope.launch { openProgress.animateTo(0f) } },
                        )
                    }
                }

                if (showQueue) {
                    QueueScreen(vm) { showQueue = false }
                }

                if (showFolders) {
                    FoldersScreen(vm) {
                        vm.confirmFolders()
                        showFolders = false
                    }
                }
            }

            val target = menuTarget
            if (target != null) {
                TrackMenuDialog(
                    vm = vm,
                    target = target,
                    onDismiss = { menuTarget = null },
                    onPickCover = { a -> pickImage(a.key, false) },
                    onDownloadCover = { a -> downloadCover(a) },
                    onRemoveCover = { a ->
                        CoverStore.delete(CoverStore.albumFile(context, a.key))
                        ArtLoader.invalidateAll()
                        toast("Capa removida")
                    },
                    onDelete = { ts -> deleteTarget = ts },
                    onShare = { t -> share(t) },
                    onOpenArtist = { name ->
                        showQueue = false
                        scope.launch { openProgress.snapTo(0f) }
                        stack = stack + Route.Artist(name)
                    },
                    onAddToPlaylist = { ts -> playlistTarget = ts },
                )
            }

            val toPlaylist = playlistTarget
            if (toPlaylist != null) {
                PlaylistPickerDialog(vm, toPlaylist) { playlistTarget = null }
            }

            val toDelete = deleteTarget
            if (toDelete != null) {
                ConfirmDialog(
                    title = "Excluir do celular?",
                    text = if (toDelete.size == 1) {
                        "\"${toDelete[0].title}\" será apagada do celular. Isso não pode ser desfeito."
                    } else {
                        "${toDelete.size} músicas serão apagadas do celular. Isso não pode ser desfeito."
                    },
                    confirmLabel = "Excluir",
                    onConfirm = {
                        startDelete(toDelete)
                        deleteTarget = null
                    },
                    onDismiss = { deleteTarget = null },
                )
            }

            if (clearDialog) {
                ConfirmDialog(
                    title = "Apagar o histórico?",
                    text = "Tem certeza que quer apagar o histórico? Isso não pode ser desfeito.",
                    confirmLabel = "Apagar",
                    extraButton = "Salvar cópia antes" to {
                        exportLauncher.launch("historico-meuplayer.txt")
                    },
                    onConfirm = {
                        vm.clearHistory()
                        clearDialog = false
                        toast("Histórico apagado")
                    },
                    onDismiss = { clearDialog = false },
                )
            }
        }
    }
}

/** Barra de cima: título da página, busca (só na Biblioteca) e menu de três pontinhos. */
@Composable
private fun TopBar(
    title: String,
    palette: Palette,
    showSearch: Boolean,
    st: AppState,
    onFolders: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val lib = st.library
    val searching = showSearch && lib.searching
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.bar)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(64.dp)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searching) {
            TextField(
                value = lib.query,
                onValueChange = { lib.query = it },
                placeholder = { Text("Buscar", color = Muted) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                ),
            )
        } else {
            Text(
                title,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        if (showSearch) {
            IconButton(onClick = {
                lib.searching = !lib.searching
                if (!lib.searching) lib.query = ""
            }) {
                AppIcon(if (lib.searching) R.drawable.ic_close else R.drawable.ic_search)
            }
        }
        if (!searching) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    AppIcon(R.drawable.ic_more_vert)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Pastas de música") },
                        onClick = {
                            menuOpen = false
                            onFolders()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Salvar histórico de plays") },
                        onClick = {
                            menuOpen = false
                            onExport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Restaurar histórico de plays") },
                        onClick = {
                            menuOpen = false
                            onImport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Apagar histórico", color = DangerRed) },
                        onClick = {
                            menuOpen = false
                            onClearHistory()
                        },
                    )
                }
            }
        }
    }
}
