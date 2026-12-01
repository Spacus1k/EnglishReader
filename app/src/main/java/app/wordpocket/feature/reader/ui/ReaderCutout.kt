package app.wordpocket.feature.reader.ui

import androidx.compose.ui.geometry.Rect

/** Choose the widest horizontal title space beside a camera hole without reserving a top strip. */
internal fun safeReaderTitleBounds(bounds: Rect, cutouts: List<Rect>, gap: Float): Rect {
    if (bounds.width <= 0f) return bounds
    var spaces = listOf(bounds)
    cutouts.filter { it.top < bounds.bottom && it.bottom > bounds.top }.forEach { cutout ->
        val left = cutout.left - gap
        val right = cutout.right + gap
        spaces = spaces.flatMap { space ->
            if (right <= space.left || left >= space.right) listOf(space)
            else buildList {
                if (left > space.left) add(space.copy(right = left.coerceAtMost(space.right)))
                if (right < space.right) add(space.copy(left = right.coerceAtLeast(space.left)))
            }
        }
    }
    return spaces.maxByOrNull { it.width } ?: bounds
}
