package com.meuplayer.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Alça de rolagem rápida para listas. [labelFor] devolve a letra mostrada enquanto arrasta. */
@Composable
fun ListFastScroller(
    state: LazyListState,
    modifier: Modifier = Modifier,
    labelFor: (Int) -> String,
) {
    val scope = rememberCoroutineScope()
    FastScroller(
        modifier = modifier,
        totalItems = state.layoutInfo.totalItemsCount,
        firstVisibleIndex = state.firstVisibleItemIndex,
        visibleItems = state.layoutInfo.visibleItemsInfo.size,
        isScrolling = state.isScrollInProgress,
        labelFor = labelFor,
        onScrollTo = { index -> scope.launch { state.scrollToItem(index) } },
    )
}

/** Alça de rolagem rápida para grades. */
@Composable
fun GridFastScroller(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    labelFor: (Int) -> String,
) {
    val scope = rememberCoroutineScope()
    FastScroller(
        modifier = modifier,
        totalItems = state.layoutInfo.totalItemsCount,
        firstVisibleIndex = state.firstVisibleItemIndex,
        visibleItems = state.layoutInfo.visibleItemsInfo.size,
        isScrolling = state.isScrollInProgress,
        labelFor = labelFor,
        onScrollTo = { index -> scope.launch { state.scrollToItem(index) } },
    )
}

@Composable
private fun FastScroller(
    modifier: Modifier,
    totalItems: Int,
    firstVisibleIndex: Int,
    visibleItems: Int,
    isScrolling: Boolean,
    labelFor: (Int) -> String,
    onScrollTo: (Int) -> Unit,
) {
    // Só aparece em listas longas.
    if (totalItems < 30 || totalItems <= visibleItems * 2) return

    val density = LocalDensity.current
    val thumbHeight = 64.dp
    val thumbPx = with(density) { thumbHeight.toPx() }
    val bubbleGapPx = with(density) { 48.dp.roundToPx() }

    var heightPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var show by remember { mutableStateOf(false) }

    val maxIndex = (totalItems - visibleItems).coerceAtLeast(1)
    val listFraction = (firstVisibleIndex.toFloat() / maxIndex).coerceIn(0f, 1f)
    val trackPx = (heightPx - thumbPx).coerceAtLeast(1f)

    val listFractionState = rememberUpdatedState(listFraction)
    val trackPxState = rememberUpdatedState(trackPx)
    val maxIndexState = rememberUpdatedState(maxIndex)
    val onScrollToState = rememberUpdatedState(onScrollTo)

    LaunchedEffect(isScrolling, dragging) {
        if (isScrolling || dragging) {
            show = true
        } else {
            delay(1500)
            show = false
        }
    }
    val alpha by animateFloatAsState(if (show) 1f else 0f, label = "fastScroll")
    val fraction = if (dragging) dragFraction else listFraction

    Box(modifier.fillMaxSize().onSizeChanged { heightPx = it.height }) {
        if (alpha > 0.01f) {
            if (dragging) {
                val label = labelFor((dragFraction * maxIndex).roundToInt())
                if (label.isNotEmpty()) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset {
                                IntOffset(-bubbleGapPx, (fraction * trackPx).roundToInt())
                            }
                            .size(64.dp)
                            .background(Color(0xE6000000), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (fraction * trackPx).roundToInt()) }
                    .width(36.dp)
                    .height(thumbHeight)
                    .alpha(alpha)
                    .then(
                        if (show) {
                            Modifier.pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragging = true
                                        dragFraction = listFractionState.value
                                    },
                                    onDragEnd = { dragging = false },
                                    onDragCancel = { dragging = false },
                                    onVerticalDrag = { change, amount ->
                                        change.consume()
                                        dragFraction = (dragFraction + amount / trackPxState.value)
                                            .coerceIn(0f, 1f)
                                        onScrollToState.value(
                                            (dragFraction * maxIndexState.value).roundToInt(),
                                        )
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier
                        .padding(end = 4.dp)
                        .width(if (dragging) 12.dp else 8.dp)
                        .fillMaxHeight()
                        .background(
                            if (dragging) Color(0xFFE8A0B4) else Color(0xCC9C7DBD),
                            RoundedCornerShape(6.dp),
                        ),
                )
            }
        }
    }
}
