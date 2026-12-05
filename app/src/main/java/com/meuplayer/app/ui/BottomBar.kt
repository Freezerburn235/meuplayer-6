@file:OptIn(ExperimentalFoundationApi::class)

package com.meuplayer.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import com.meuplayer.app.Track
import kotlinx.coroutines.isActive

/** Altura da barra (sem contar a parte do disco que sobe e a barra de navegação do Android). */
val BarHeight = 56.dp
private val DiscSize = 96.dp
private val DiscOverhang = 34.dp

private val navIcons = listOf(
    R.drawable.ic_nav_library,
    R.drawable.ic_nav_top,
    R.drawable.ic_nav_discover,
    R.drawable.ic_nav_games,
)

/** Ângulo de um disco girando. Só muda enquanto [playing] for verdadeiro. */
class Spin {
    var angle by mutableFloatStateOf(0f)
}

@Composable
fun rememberSpin(playing: Boolean, degreesPerSecond: Float): Spin {
    val spin = remember { Spin() }
    LaunchedEffect(playing) {
        if (playing) {
            var last = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                spin.angle = (spin.angle + (now - last) / 1_000_000_000f * degreesPerSecond) % 360f
                last = now
            }
        }
    }
    return spin
}

/** Disco de vinil preto com a capa no meio. Sem música, é só o disco preto liso. */
@Composable
fun VinylDisc(
    track: Track?,
    spin: Spin,
    modifier: Modifier = Modifier,
    coverFraction: Float = 0.6f,
    hole: Dp = 10.dp,
    large: Boolean = false,
    alternates: List<Long> = emptyList(),
) {
    Box(
        modifier.graphicsLayer { rotationZ = spin.angle },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Color(0xFF111111), radius = r)
            for (i in 1..9) {
                drawCircle(
                    Color.White.copy(alpha = 0.06f),
                    radius = r * (1f - i * 0.035f),
                    style = Stroke(width = 1.2f),
                )
            }
        }
        if (track != null) {
            ArtImage(
                track.id,
                Modifier.fillMaxSize(coverFraction).clip(CircleShape),
                large = large,
                albumId = track.albumId,
                alternates = alternates,
                albumKey = track.albumKey,
            )
            Box(
                Modifier
                    .size(hole)
                    .background(Color(0xFF111111), CircleShape)
                    .border(1.dp, Color(0x66FFFFFF), CircleShape),
            )
        }
    }
}

/**
 * Barra de baixo: dois ícones, o disco no meio (mini player) e dois ícones.
 * Disco: toque abre o player, toque duplo dá play/pause, arrastar para cima também abre.
 * O ícone da página atual sobe num círculo de destaque.
 */
@Composable
fun BottomBar(
    selected: Int,
    palette: Palette,
    vm: MusicViewModel,
    discGestures: Modifier,
    onSelect: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val track = vm.currentTrack
    val spin = rememberSpin(vm.isPlaying, 40f)

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(BarHeight + DiscOverhang).clipToBounds()) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(BarHeight)
                    .background(palette.bar),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavSlot(0, selected, palette, onSelect, Modifier.weight(1f))
                NavSlot(1, selected, palette, onSelect, Modifier.weight(1f))
                Spacer(Modifier.width(DiscSize))
                NavSlot(2, selected, palette, onSelect, Modifier.weight(1f))
                NavSlot(3, selected, palette, onSelect, Modifier.weight(1f))
            }
            VinylDisc(
                track = track,
                spin = spin,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(DiscSize)
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0x55FFFFFF), CircleShape)
                    .then(
                        if (track != null) {
                            Modifier.combinedClickable(
                                onClick = onOpenPlayer,
                                onDoubleClick = { vm.togglePlay() },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .then(if (track != null) discGestures else Modifier),
                coverFraction = 0.58f,
                hole = 9.dp,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .background(palette.bar)
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
    }
}

@Composable
private fun NavSlot(
    page: Int,
    selected: Int,
    palette: Palette,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val isSelected = page == selected
    val lift by animateDpAsState(if (isSelected) (-14).dp else 0.dp, label = "navLift")
    val bubble by animateFloatAsState(if (isSelected) 1f else 0f, label = "navBubble")
    Box(
        modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onSelect(page) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .offset(y = lift)
                .size(46.dp)
                .graphicsLayer {
                    scaleX = bubble
                    scaleY = bubble
                }
                .background(Accent, CircleShape),
        )
        AppIcon(
            navIcons[page],
            Modifier.offset(y = lift).size(24.dp),
            tint = if (isSelected) palette.bg else Muted,
        )
    }
}
