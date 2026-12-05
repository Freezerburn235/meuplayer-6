package com.meuplayer.app

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Size
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Serviço que toca a música em segundo plano e mostra a notificação.
 * A notificação tem anterior / play / próxima e, além disso,
 * botões de REPETIR e ALEATÓRIO (o ponto que faltava no seu player antigo).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    private val writer = Executors.newSingleThreadExecutor()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Música atual e quanto dela foi realmente ouvido (arrastar a barra não conta). */
    private var currentItem: MediaItem? = null
    private var listenedMs = 0L
    private var lastTick = 0L
    private var counted = false
    private var recorded = false

    private val ticker = object : Runnable {
        override fun run() {
            val player = mediaSession?.player ?: return
            val now = android.os.SystemClock.elapsedRealtime()
            if (player.isPlaying) {
                listenedMs += (now - lastTick).coerceIn(0L, 2000L)
                checkThresholds(player)
                handler.postDelayed(this, 500)
            }
            lastTick = now
        }
    }

    private fun startItem(item: MediaItem?) {
        currentItem = item
        listenedMs = 0L
        counted = false
        recorded = false
        lastTick = android.os.SystemClock.elapsedRealtime()
    }

    private fun checkThresholds(player: Player) {
        val item = currentItem ?: return
        // Entra em "Reproduções recentes" depois de 5 s tocando.
        if (!recorded && listenedMs >= 5_000L) {
            recorded = true
            record(item, play = false)
        }
        // Conta 1 play quando 90% da música foi ouvida.
        val duration = player.duration
        if (!counted && duration != C.TIME_UNSET && duration > 0 && listenedMs >= duration * 9 / 10) {
            counted = true
            record(item, play = true)
        }
    }

    override fun onCreate() {
        super.onCreate()

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val session = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .setBitmapLoader(ArtBitmapLoader(this))
            .build()
        mediaSession = session

        player.addListener(object : Player.Listener {
            // Cada música (ou cada volta do "repetir uma") começa uma nova contagem de tempo ouvido.
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                startItem(mediaItem)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                lastTick = android.os.SystemClock.elapsedRealtime()
                if (isPlaying) {
                    handler.removeCallbacks(ticker)
                    handler.post(ticker)
                } else {
                    handler.removeCallbacks(ticker)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                session.setCustomLayout(buildLayout(player))
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                session.setCustomLayout(buildLayout(player))
            }
        })
        session.setCustomLayout(buildLayout(player))
    }

    private fun record(item: MediaItem, play: Boolean) {
        val id = item.mediaId.toLongOrNull() ?: return
        val appContext = applicationContext
        writer.execute {
            val key = MusicRepository.fileKeyFor(appContext, id) ?: return@execute
            if (play) PlayLog.append(appContext, key) else PlayLog.recordRecent(appContext, key)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun buildLayout(player: Player): ImmutableList<CommandButton> {
        val repeatIcon = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_all
            Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one
            else -> R.drawable.ic_repeat_off
        }
        val repeat = CommandButton.Builder()
            .setDisplayName("Repetir")
            .setIconResId(repeatIcon)
            .setSessionCommand(SessionCommand(ACTION_REPEAT, Bundle.EMPTY))
            .build()

        val shuffle = CommandButton.Builder()
            .setDisplayName("Aleatório")
            .setIconResId(
                if (player.shuffleModeEnabled) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off,
            )
            .setSessionCommand(SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY))
            .build()

        return ImmutableList.of(repeat, shuffle)
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(buildLayout(session.player))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                ACTION_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                ACTION_REPEAT -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(mediaItems)
    }

    companion object {
        const val ACTION_SHUFFLE = "com.meuplayer.app.SHUFFLE"
        const val ACTION_REPEAT = "com.meuplayer.app.REPEAT"
    }
}

/** Busca a capa embutida no arquivo de áudio para mostrar na notificação. */
@OptIn(UnstableApi::class)
class ArtBitmapLoader(private val context: Context) : BitmapLoader {
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        executor.submit(
            Callable<Bitmap> {
                BitmapFactory.decodeByteArray(data, 0, data.size)
                    ?: throw IllegalStateException("Não foi possível decodificar a imagem")
            },
        )

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        executor.submit(
            Callable<Bitmap> {
                val id = ContentUris.parseId(uri)
                ArtLoader.fetch(context, id, 512, null)
                    ?: throw IllegalStateException("Sem capa")
            },
        )
}
