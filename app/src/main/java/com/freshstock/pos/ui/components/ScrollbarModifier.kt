package com.freshstock.pos.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a subtle always-visible vertical scrollbar thumb whenever content overflows.
 */
fun Modifier.drawVerticalScrollbar(
    scrollState: ScrollState,
    thumbColor: Color = Color(0x4D0F2544),
    width: Dp = 5.dp
): Modifier = drawWithContent {
    drawContent()
    val maxScroll = scrollState.maxValue
    if (maxScroll > 0) {
        val viewportHeight = size.height
        val totalHeight = viewportHeight + maxScroll
        val thumbHeight = ((viewportHeight / totalHeight) * viewportHeight).coerceAtLeast(32.dp.toPx())
        val scrollFraction = scrollState.value.toFloat() / maxScroll.toFloat()
        val thumbTop = scrollFraction * (viewportHeight - thumbHeight)
        val strokePx = width.toPx()
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(size.width - strokePx - 2.dp.toPx(), thumbTop),
            size = Size(strokePx, thumbHeight),
            cornerRadius = CornerRadius(strokePx / 2f, strokePx / 2f)
        )
    }
}

fun Modifier.drawVerticalScrollbar(
    listState: LazyListState,
    thumbColor: Color = Color(0x4D0F2544),
    width: Dp = 5.dp
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = listState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    if (totalItems > 0 && visibleItems.size < totalItems) {
        val viewportHeight = size.height
        val proportionVisible = visibleItems.size.toFloat() / totalItems.toFloat()
        val thumbHeight = (proportionVisible * viewportHeight).coerceAtLeast(36.dp.toPx())
        val scrollableItems = (totalItems - visibleItems.size).coerceAtLeast(1)
        val scrollFraction = (listState.firstVisibleItemIndex.toFloat() / scrollableItems.toFloat()).coerceIn(0f, 1f)
        val thumbTop = scrollFraction * (viewportHeight - thumbHeight)
        val strokePx = width.toPx()
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(size.width - strokePx - 2.dp.toPx(), thumbTop),
            size = Size(strokePx, thumbHeight),
            cornerRadius = CornerRadius(strokePx / 2f, strokePx / 2f)
        )
    }
}

fun Modifier.drawVerticalScrollbar(
    gridState: LazyGridState,
    columns: Int,
    thumbColor: Color = Color(0x4D0F2544),
    width: Dp = 5.dp
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = gridState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    if (totalItems > 0 && visibleItems.size < totalItems) {
        val viewportHeight = size.height
        val totalRows = ((totalItems + columns - 1) / columns).coerceAtLeast(1)
        val visibleRows = ((visibleItems.size + columns - 1) / columns).coerceAtLeast(1)
        val thumbHeight = ((visibleRows.toFloat() / totalRows.toFloat()) * viewportHeight).coerceAtLeast(36.dp.toPx())
        val scrollableItems = (totalItems - visibleItems.size).coerceAtLeast(1)
        val scrollFraction = (gridState.firstVisibleItemIndex.toFloat() / scrollableItems.toFloat()).coerceIn(0f, 1f)
        val thumbTop = scrollFraction * (viewportHeight - thumbHeight)
        val strokePx = width.toPx()
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(size.width - strokePx - 2.dp.toPx(), thumbTop),
            size = Size(strokePx, thumbHeight),
            cornerRadius = CornerRadius(strokePx / 2f, strokePx / 2f)
        )
    }
}
