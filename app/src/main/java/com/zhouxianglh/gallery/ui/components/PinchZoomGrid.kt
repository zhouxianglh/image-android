package com.zhouxianglh.gallery.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * A vertical grid whose column count can be changed with a two-finger pinch.
 * Single-finger drags are left alone so normal scrolling still works.
 */
@Composable
fun PinchZoomGrid(
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    minColumns: Int,
    maxColumns: Int,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    content: LazyGridScope.() -> Unit,
) {
    val currentColumns by rememberUpdatedState(columns)
    val change by rememberUpdatedState(onColumnsChange)
    var accumulated by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size >= 2) {
                        val zoom = event.calculateZoom()
                        if (zoom != 1f) {
                            accumulated *= zoom
                            when {
                                accumulated > 1.35f && currentColumns > minColumns -> {
                                    change(currentColumns - 1)
                                    accumulated = 1f
                                }
                                accumulated < 0.72f && currentColumns < maxColumns -> {
                                    change(currentColumns + 1)
                                    accumulated = 1f
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceIn(minColumns, maxColumns)),
            state = gridState,
            content = content,
        )
    }
}

/** Spacing used between grid cells. */
val gridSpacing = 2.dp
