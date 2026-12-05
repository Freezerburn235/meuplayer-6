package com.meuplayer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.R
import kotlin.math.roundToInt

private val RowHeight = 64.dp

/**
 * Fila de reprodução. Toque numa música para pular até ela, no X para tirar da fila,
 * e arraste a alça de três linhas (à direita) para mudar a ordem.
 */
@Composable
fun QueueScreen(vm: MusicViewModel, onClose: () -> Unit) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (vm.queueIndex - 2).coerceAtLeast(0),
    )
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var savingPlaylist by remember { mutableStateOf(false) }
    val palette = LocalPalette.current

    if (savingPlaylist) {
        PlaylistPickerDialog(
            vm = vm,
            tracks = vm.queue.mapNotNull { vm.trackById(it) },
            onDismiss = { savingPlaylist = false },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(palette.bg)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.bar)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { AppIcon(R.drawable.ic_arrow_back) }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(
                    "Fila de reprodução",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text("${vm.queue.size} músicas", color = Muted, fontSize = 13.sp)
            }
            Text(
                "SALVAR COMO PLAYLIST",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                modifier = Modifier
                    .clickable { savingPlaylist = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        LazyColumn(Modifier.weight(1f), state = listState) {
            itemsIndexed(vm.queue) { index, id ->
                val track = vm.trackById(id)
                val current = index == vm.queueIndex

                val target = if (dragFrom >= 0) {
                    (dragFrom + (dragOffset / rowPx).roundToInt()).coerceIn(0, vm.queue.lastIndex)
                } else {
                    -1
                }
                val shift = when {
                    dragFrom < 0 -> 0f
                    index == dragFrom -> dragOffset
                    dragFrom < index && index <= target -> -rowPx
                    target <= index && index < dragFrom -> rowPx
                    else -> 0f
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(RowHeight)
                        .zIndex(if (index == dragFrom) 1f else 0f)
                        .graphicsLayer { translationY = shift }
                        .background(
                            if (index == dragFrom) Color(0xFF5A2A8A)
                            else if (current) Color(0x33FFFFFF)
                            else Color.Transparent,
                        )
                        .clickable { vm.jumpTo(index) }
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtImage(
                        track?.id,
                        Modifier.size(44.dp),
                        albumId = track?.albumId,
                        albumKey = track?.albumKey,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track?.title ?: "Música indisponível",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track?.artist ?: "",
                            color = Muted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { vm.removeFromQueue(index) }) {
                        AppIcon(R.drawable.ic_close, Modifier.size(20.dp), tint = Muted)
                    }
                    Box(
                        Modifier
                            .size(width = 52.dp, height = RowHeight)
                            .pointerInput(index) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragFrom = index
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    },
                                    onDragEnd = {
                                        val to = (dragFrom + (dragOffset / rowPx).roundToInt())
                                            .coerceIn(0, vm.queue.lastIndex)
                                        if (dragFrom >= 0 && to != dragFrom) vm.moveInQueue(dragFrom, to)
                                        dragFrom = -1
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragFrom = -1
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(R.drawable.ic_drag_handle, Modifier.size(26.dp), tint = Muted)
                    }
                }
            }
        }

        Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars))
    }
}
