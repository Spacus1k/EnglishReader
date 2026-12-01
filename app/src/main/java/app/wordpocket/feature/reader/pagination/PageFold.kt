package app.wordpocket.feature.reader.pagination

import kotlin.math.abs

data class FoldPoint(val x: Float, val y: Float) {
    operator fun plus(other: FoldPoint) = FoldPoint(x + other.x, y + other.y)
    operator fun minus(other: FoldPoint) = FoldPoint(x - other.x, y - other.y)
    operator fun times(value: Float) = FoldPoint(x * value, y * value)
    fun dot(other: FoldPoint) = x * other.x + y * other.y
}

data class PageFold(val stationary: List<FoldPoint>, val flap: List<FoldPoint>, val crease: List<FoldPoint>)

/** Reflect a sheet about the perpendicular bisector of corner→finger: the corner lands exactly at the finger. */
fun pageFold(width: Float, height: Float, corner: FoldPoint, finger: FoldPoint): PageFold {
    val sheet = listOf(FoldPoint(0f, 0f), FoldPoint(width, 0f), FoldPoint(width, height), FoldPoint(0f, height))
    val normal = corner - finger
    val mid = (corner + finger) * .5f
    val lengthSquared = normal.dot(normal)
    if (lengthSquared < .01f) return PageFold(sheet, emptyList(), emptyList())
    fun signed(point: FoldPoint) = (point - mid).dot(normal)
    fun clip(positive: Boolean): List<FoldPoint> = buildList {
        sheet.indices.forEach { index ->
            val a = sheet[index]
            val b = sheet[(index + 1) % sheet.size]
            val da = signed(a)
            val db = signed(b)
            val insideA = if (positive) da >= 0 else da <= 0
            val insideB = if (positive) db >= 0 else db <= 0
            if (insideA) add(a)
            if (insideA != insideB) add(a + (b - a) * (da / (da - db)))
        }
    }
    val moving = clip(true)
    val crease = moving.filter { abs(signed(it)) < .01f * (width + height).coerceAtLeast(1f) }
    val flap = moving.map { point -> point - normal * (2f * signed(point) / lengthSquared) }
    return PageFold(clip(false), flap, crease)
}

/** Turn a straight, full edge. Cross-axis movement never produces a diagonal corner fold. */
fun pageEdgeFold(width: Float, height: Float, vertical: Boolean, direction: Int, displacement: Float): PageFold {
    val extent = if (vertical) height else width
    val progress = (-displacement * direction / extent.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val edge = if (direction > 0) extent else 0f
    val movingEdge = edge - direction * 2f * extent * progress
    val origin = if (vertical) FoldPoint(0f, edge) else FoldPoint(edge, 0f)
    val target = if (vertical) FoldPoint(0f, movingEdge) else FoldPoint(movingEdge, 0f)
    return pageFold(width, height, origin, target)
}

fun volumePageDirection(keyCode: Int): Int? = when (keyCode) {
    25 -> 1 // Android KEYCODE_VOLUME_DOWN
    24 -> -1 // Android KEYCODE_VOLUME_UP
    else -> null
}
