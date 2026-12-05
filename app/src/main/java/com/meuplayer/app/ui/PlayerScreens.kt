package com.meuplayer.app.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R

private val SoftWhite = Color(0xB3FFFFFF)
private val DimWhite = Color(0x80FFFFFF)

/**
 * Tela do player: fundo sólido na cor da capa, vinil grande girando (um pedacinho cortado no topo),
 * agulha da vitrola, barra de progresso em linha e volume discreto no rodapé.
 */
@Composable
fun NowPlayingScreen(vm: MusicViewModel, onOpenQueue: () -> Unit, onClose: () -> Unit) {
    val track = vm.currentTrack
    val bg by animateColorAsState(
        rememberVividColor(track?.id, track?.albumKey),
        animationSpec = tween(500),
        label = "npBg",
    )

    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = if (vm.durationMs > 0) (vm.positionMs.toFloat() / vm.durationMs).coerceIn(0f, 1f) else 0f

    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }

    val spin = rememberSpin(vm.isPlaying, 45f)
    val armAngle by animateFloatAsState(
        targetValue = if (vm.isPlaying) 24f else -6f,
        animationSpec = tween(700),
        label = "arm",
    )
    val alternates = remember(track?.id) {
        albumAlternates(track?.let { vm.library.albumOf(it) }, track?.id ?: -1L)
    }

    Column(Modifier.fillMaxSize().background(bg)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clipToBounds(),
        ) {
            val w = maxWidth
            VinylDisc(
                track = track,
                spin = spin,
                modifier = Modifier.size(w).offset(y = -(w * 0.04f)),
                coverFraction = 0.62f,
                hole = 16.dp,
                large = true,
                alternates = alternates,
            )
            Canvas(Modifier.fillMaxSize()) {
                val pivot = Offset(size.width * 0.9f, size.height * 0.1f)
                val len = size.height * 0.52f
                rotate(degrees = armAngle, pivot = pivot) {
                    drawLine(
                        Color(0xFFE4E0EA),
                        pivot,
                        Offset(pivot.x, pivot.y + len),
                        strokeWidth = 7.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        Color(0xFFCFCAD8),
                        Offset(pivot.x, pivot.y + len - 14.dp.toPx()),
                        Offset(pivot.x, pivot.y + len + 6.dp.toPx()),
                        strokeWidth = 14.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(Color(0xFFE4E0EA), radius = 16.dp.toPx(), center = pivot)
                drawCircle(bg, radius = 6.dp.toPx(), center = pivot)
            }
            // alça para fechar (também dá para arrastar a tela para baixo)
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 30.dp, vertical = 10.dp),
            ) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(Color(0x88FFFFFF), RoundedCornerShape(50)),
                )
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${track?.artist.orEmpty()} – ${track?.album.orEmpty()}".uppercase(),
                    color = SoftWhite,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track?.title.orEmpty(),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            Column(Modifier.fillMaxWidth()) {
                ThinSeekBar(
                    fraction = dragging ?: fraction,
                    onChange = { dragging = it },
                    onFinish = {
                        dragging?.let { vm.seekTo((it * vm.durationMs).toLong()) }
                        dragging = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val shown = ((dragging ?: fraction) * vm.durationMs).toLong()
                    Text(formatTime(shown), color = SoftWhite, fontSize = 12.sp)
                    Text(formatTime(vm.durationMs), color = SoftWhite, fontSize = 12.sp)
                }
            }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = vm::cycleRepeat) {
                        AppIcon(
                            when (vm.repeatMode) {
                                Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one
                                Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_all
                                else -> R.drawable.ic_repeat_off
                            },
                            Modifier.size(24.dp),
                            tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) DimWhite else Color.White,
                        )
                    }
                    RoundButton(44.dp, vm::previous) {
                        AppIcon(R.drawable.ic_skip_previous, Modifier.size(22.dp))
                    }
                    Box(
                        Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = vm::togglePlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            if (vm.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                            Modifier.size(32.dp),
                            tint = bg,
                        )
                    }
                    RoundButton(44.dp, vm::next) {
                        AppIcon(R.drawable.ic_skip_next, Modifier.size(22.dp))
                    }
                    IconButton(onClick = vm::toggleShuffle) {
                        AppIcon(
                            if (vm.shuffleOn) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle_off,
                            Modifier.size(24.dp),
                            tint = if (vm.shuffleOn) Color.White else DimWhite,
                        )
                    }
                }
                if (vm.queue.isNotEmpty()) {
                    // posição da música na fila
                    Text(
                        text = "${vm.queueIndex + 1}/${vm.queue.size}",
                        color = SoftWhite,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ic_volume, Modifier.size(18.dp), tint = SoftWhite)
                Spacer(Modifier.width(10.dp))
                ThinSeekBar(
                    fraction = (volume / maxVolume).coerceIn(0f, 1f),
                    onChange = {
                        volume = it * maxVolume
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume.toInt(), 0)
                    },
                    onFinish = {},
                    modifier = Modifier.weight(1f),
                    color = SoftWhite,
                    thumb = 5.dp,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { track?.let { vm.toggleFavorite(it) } }) {
                    AppIcon(
                        if (track != null && vm.isFavorite(track)) R.drawable.ic_favorite
                        else R.drawable.ic_favorite_border,
                        Modifier.size(26.dp),
                    )
                }
                IconButton(onClick = onOpenQueue) {
                    AppIcon(R.drawable.ic_queue, Modifier.size(26.dp))
                }
            }
        }
    }
}

/** Barra fina (progresso ou volume): toque ou arraste para mudar. */
@Composable
private fun ThinSeekBar(
    fraction: Float,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = Color(0x4DFFFFFF),
    thumb: Dp = 6.dp,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    Box(
        modifier
            .height(30.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    change((offset.x / widthPx).coerceIn(0f, 1f))
                    finish()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> change((offset.x / widthPx).coerceIn(0f, 1f)) },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                    onHorizontalDrag = { pointer, _ ->
                        pointer.consume()
                        change((pointer.position.x / widthPx).coerceIn(0f, 1f))
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2f
            val stroke = 3.dp.toPx()
            drawLine(trackColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
            val x = size.width * fraction.coerceIn(0f, 1f)
            drawLine(color, Offset(0f, y), Offset(x, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(color, radius = thumb.toPx(), center = Offset(x, y))
        }
    }
}

@Composable
private fun RoundButton(size: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(size)
            .border(1.5.dp, Color(0xCCFFFFFF), CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
