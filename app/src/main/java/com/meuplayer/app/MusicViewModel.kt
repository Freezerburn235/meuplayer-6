package com.meuplayer.app

import android.app.Application
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar

class MusicViewModel(app: Application) : AndroidViewModel(app) {

    var library by mutableStateOf(Library.Empty)
        private set
    var loaded by mutableStateOf(false)
        private set

    private val prefs = app.getSharedPreferences("meuplayer", Context.MODE_PRIVATE)

    /** Já escolheu as pastas pelo menos uma vez? */
    var foldersChosen by mutableStateOf(prefs.getBoolean("folders_chosen", false))
        private set

    /** Pastas escolhidas (cada uma vale também para as subpastas dela). Ex.: "Música/". */
    var selectedFolders by mutableStateOf<Set<String>>(
        prefs.getStringSet("folders", emptySet())?.toSet() ?: emptySet(),
    )
        private set

    /** Todas as pastas do celular que têm música, com a quantidade de arquivos. */
    var folderCounts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    private var allTracks: List<Track> = emptyList()
    private var allById by mutableStateOf<Map<Long, Track>>(emptyMap())

    /** Plays por música (neste mês, neste ano, desde sempre). */
    var counts by mutableStateOf(Counts.Empty)
        private set

    /** Todos os plays (com data), para a aba Histórico. */
    var plays by mutableStateOf<List<Play>>(emptyList())
        private set

    /** Últimas músicas ouvidas (identificadores), a mais nova primeiro. */
    var recent by mutableStateOf<List<String>>(emptyList())
        private set

    var favorites by mutableStateOf<Set<String>>(
        prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet(),
    )
        private set

    /** Coroadas: entradas "ano-mês<TAB>fileKey" (ex.: "2027-01<TAB>Música/x.mp3"). */
    var crowned by mutableStateOf<Set<String>>(
        prefs.getStringSet("crowned", emptySet())?.toSet() ?: emptySet(),
    )
        private set

    var playlists by mutableStateOf<List<Playlist>>(loadPlaylists())
        private set

    /** Textos sobre os artistas (chave = nome normalizado do artista). */
    var bios by mutableStateOf<Map<String, String>>(loadBios())
        private set

    /** Fila de reprodução (ids das músicas, na ordem da fila) e posição da atual. */
    var queue by mutableStateOf<List<Long>>(emptyList())
        private set
    var queueIndex by mutableIntStateOf(0)
        private set

    var currentTrackId by mutableStateOf<Long?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var shuffleOn by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set

    val currentTrack: Track?
        get() = currentTrackId?.let { library.trackById[it] ?: allById[it] }

    private var controller: MediaController? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) refreshQueue(player)
        }
    }

    init {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        future.addListener(
            {
                try {
                    val c = future.get()
                    controller = c
                    c.addListener(listener)
                    sync(c)
                    refreshQueue(c)
                } catch (e: Exception) {
                    // sem conexão com o serviço: os botões simplesmente não fazem nada
                }
            },
            ContextCompat.getMainExecutor(ctx),
        )

        // Recalcula os plays sempre que o histórico muda.
        viewModelScope.launch {
            PlayLog.revision.collect {
                val snap = withContext(Dispatchers.Default) { PlayLog.snapshot(ctx) }
                val c = withContext(Dispatchers.Default) { computeCounts(snap) }
                val rec = withContext(Dispatchers.Default) { PlayLog.recentKeys(ctx) }
                plays = snap
                counts = c
                recent = rec
            }
        }

        // Atualiza a posição da música enquanto toca.
        viewModelScope.launch {
            while (true) {
                controller?.let { if (it.isPlaying) positionMs = it.currentPosition }
                delay(400)
            }
        }
    }

    private fun sync(p: Player) {
        currentTrackId = p.currentMediaItem?.mediaId?.toLongOrNull()
        isPlaying = p.isPlaying
        shuffleOn = p.shuffleModeEnabled
        repeatMode = p.repeatMode
        durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        positionMs = p.currentPosition
        queueIndex = p.currentMediaItemIndex
    }

    private fun refreshQueue(p: Player) {
        queue = List(p.mediaItemCount) { p.getMediaItemAt(it).mediaId.toLongOrNull() ?: -1L }
    }

    fun loadLibrary() {
        viewModelScope.launch {
            allTracks = MusicRepository.scan(getApplication())
            allById = allTracks.associateBy { it.id }
            folderCounts = allTracks.groupingBy { it.folder }.eachCount()
            if (!foldersChosen && selectedFolders.isEmpty()) {
                selectedFolders = guessMusicFolders(folderCounts.keys)
            }
            rebuild()
            loaded = true
        }
    }

    private suspend fun rebuild() {
        val selected = selectedFolders
        val all = allTracks
        library = withContext(Dispatchers.Default) {
            MusicRepository.build(all.filter { t -> selected.any { t.folder.startsWith(it) } })
        }
    }

    fun toggleFolder(prefix: String) {
        selectedFolders = if (prefix in selectedFolders) selectedFolders - prefix else selectedFolders + prefix
        prefs.edit().putStringSet("folders", selectedFolders.toSet()).apply()
        viewModelScope.launch { rebuild() }
    }

    fun confirmFolders() {
        foldersChosen = true
        prefs.edit()
            .putBoolean("folders_chosen", true)
            .putStringSet("folders", selectedFolders.toSet())
            .apply()
    }

    /** Chute inicial: pastas de primeiro nível chamadas Music / Música. */
    private fun guessMusicFolders(paths: Set<String>): Set<String> {
        val names = setOf("music", "música", "musica", "musicas", "músicas")
        return paths
            .map { it.substringBefore('/') }
            .distinct()
            .filter { it.lowercase() in names }
            .map { "$it/" }
            .toSet()
    }

    // ---- plays, favoritos e fila ----

    fun yearPlays(t: Track): Int = counts.year[t.fileKey] ?: 0

    fun isFavorite(t: Track): Boolean = t.fileKey in favorites

    fun toggleFavorite(t: Track) {
        favorites = if (t.fileKey in favorites) favorites - t.fileKey else favorites + t.fileKey
        prefs.edit().putStringSet("favorites", favorites.toSet()).apply()
    }

    fun trackById(id: Long): Track? = library.trackById[id] ?: allById[id]

    fun jumpTo(index: Int) {
        val c = controller ?: return
        c.seekToDefaultPosition(index)
        c.play()
    }

    fun removeFromQueue(index: Int) {
        controller?.removeMediaItem(index)
    }

    /** Move uma música da fila de [from] para [to]. A que está tocando continua tocando. */
    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (from == to || from !in queue.indices || to !in queue.indices) return
        c.moveMediaItem(from, to)
        val list = queue.toMutableList()
        list.add(to, list.removeAt(from))
        queue = list
    }

    /** Coloca as músicas logo depois da que está tocando. */
    fun playNext(tracks: List<Track>) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(tracks, 0)
            return
        }
        c.addMediaItems(c.currentMediaItemIndex + 1, tracks.map { it.toMediaItem() })
    }

    /** Coloca as músicas no fim da fila. */
    fun enqueue(tracks: List<Track>) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(tracks, 0)
            return
        }
        c.addMediaItems(tracks.map { it.toMediaItem() })
    }

    // ---- coroadas do mês ----

    private fun monthKey(): String {
        val c = Calendar.getInstance()
        return String.format("%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    fun isCrowned(t: Track): Boolean = crowned.contains(monthKey() + "\t" + t.fileKey)

    fun toggleCrowned(t: Track) {
        val entry = monthKey() + "\t" + t.fileKey
        crowned = if (entry in crowned) crowned - entry else crowned + entry
        prefs.edit().putStringSet("crowned", crowned.toSet()).apply()
    }

    /** Músicas coroadas neste mês (as que ainda existem na biblioteca). */
    fun crownedThisMonth(): List<Track> {
        val prefix = monthKey() + "\t"
        return crowned
            .filter { it.startsWith(prefix) }
            .mapNotNull { library.trackByFileKey[it.substring(prefix.length)] }
            .sortedBy { SortKey.sortable(it.title) }
    }

    // ---- playlists ----

    private fun loadPlaylists(): List<Playlist> {
        val f = File(getApplication<Application>().filesDir, "playlists.json")
        if (!f.exists()) return emptyList()
        return try {
            val o = JSONObject(f.readText())
            val list = ArrayList<Playlist>()
            for (name in o.keys()) {
                val arr = o.getJSONArray(name)
                list.add(Playlist(name, List(arr.length()) { arr.getString(it) }))
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun savePlaylists(list: List<Playlist>) {
        playlists = list
        val o = JSONObject()
        list.forEach { o.put(it.name, JSONArray(it.keys)) }
        try {
            File(getApplication<Application>().filesDir, "playlists.json").writeText(o.toString())
        } catch (e: Exception) {
            // sem espaço ou sem permissão: a lista continua valendo até fechar o app
        }
    }

    fun createPlaylist(name: String, keys: List<String>) {
        val existing = playlists.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (existing != null) {
            addToPlaylist(existing.name, keys)
        } else {
            savePlaylists(playlists + Playlist(name, keys.distinct()))
        }
    }

    fun addToPlaylist(name: String, keys: List<String>) {
        savePlaylists(
            playlists.map { if (it.name == name) it.copy(keys = (it.keys + keys).distinct()) else it },
        )
    }

    fun removeFromPlaylist(name: String, key: String) {
        savePlaylists(
            playlists.map { if (it.name == name) it.copy(keys = it.keys.filter { k -> k != key }) else it },
        )
    }

    fun deletePlaylist(name: String) {
        savePlaylists(playlists.filter { it.name != name })
    }

    fun playlistTracks(name: String): List<Track> =
        playlists.firstOrNull { it.name == name }?.keys
            ?.mapNotNull { library.trackByFileKey[it] }
            ?: emptyList()

    // ---- textos dos artistas ----

    private fun loadBios(): Map<String, String> {
        val map = HashMap<String, String>()
        for ((k, v) in prefs.all) {
            if (k.startsWith("bio_") && v is String) map[k.removePrefix("bio_")] = v
        }
        return map
    }

    fun setBio(artistKey: String, text: String) {
        bios = bios + (artistKey to text)
        prefs.edit().putString("bio_$artistKey", text).apply()
    }

    // ---- backup e histórico ----

    fun exportBackup(out: OutputStream) {
        val extra = favorites.map { "#fav\t$it" } + crowned.map { "#crown\t$it" }
        PlayLog.exportTo(getApplication(), out, extra)
    }

    /** Junta um backup com o que já existe. Devolve quantos plays entraram. */
    fun importBackup(input: InputStream): Int {
        val favs = favorites.toMutableSet()
        val crs = crowned.toMutableSet()
        val added = PlayLog.importFrom(getApplication(), input) { line ->
            if (line.startsWith("#fav\t")) {
                favs.add(line.substring(5))
            } else if (line.startsWith("#crown\t")) {
                crs.add(line.substring(7))
            }
        }
        favorites = favs.toSet()
        crowned = crs.toSet()
        prefs.edit()
            .putStringSet("favorites", favorites.toSet())
            .putStringSet("crowned", crowned.toSet())
            .apply()
        return added
    }

    /** Apaga TODO o histórico de plays (a tela já pediu confirmação). */
    fun clearHistory() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) { PlayLog.clear(ctx) }
    }

    // ---- controles ----

    private fun Track.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(uri)
                    .build(),
            )
            .build()

    /** Toca a lista a partir da música [index]. Mantém o modo aleatório como está. */
    fun play(tracks: List<Track>, index: Int) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        c.setMediaItems(tracks.map { it.toMediaItem() }, index.coerceIn(0, tracks.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    /** Toca a lista em ordem aleatória. */
    fun playShuffled(tracks: List<Track>) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        c.shuffleModeEnabled = true
        c.setMediaItems(tracks.map { it.toMediaItem() }, tracks.indices.random(), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        val c = controller ?: return
        // Se já passou de 3 segundos, volta pro início da música; senão, vai pra anterior.
        if (c.currentPosition > 3000) c.seekTo(0) else c.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs = ms
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun onCleared() {
        controller?.release()
        controller = null
        super.onCleared()
    }
}
