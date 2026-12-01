package app.wordpocket.feature.reader.pagination

import org.junit.Assert.*
import org.junit.Test

class PageEdgeFoldTest {
    @Test fun horizontalCreaseSpansFullHeightInBothDirections() {
        listOf(1, -1).forEach { direction ->
            val fold = pageEdgeFold(400f, 600f, false, direction, -direction * 120f)
            assertTrue(fold.crease.size >= 2)
            assertEquals(0f, fold.crease.minOf { it.y }, .01f)
            assertEquals(600f, fold.crease.maxOf { it.y }, .01f)
            assertEquals(fold.crease.minOf { it.x }, fold.crease.maxOf { it.x }, .01f)
            assertEquals(4, fold.flap.size)
        }
    }

    @Test fun verticalCreaseSpansFullWidthInBothDirections() {
        listOf(1, -1).forEach { direction ->
            val fold = pageEdgeFold(400f, 600f, true, direction, -direction * 120f)
            assertEquals(0f, fold.crease.minOf { it.x }, .01f)
            assertEquals(400f, fold.crease.maxOf { it.x }, .01f)
            assertEquals(fold.crease.minOf { it.y }, fold.crease.maxOf { it.y }, .01f)
            assertEquals(4, fold.flap.size)
        }
    }

    @Test fun cancelRestoresWholePageAndOppositeDragCannotFoldWrongEdge() {
        assertTrue(pageEdgeFold(400f, 600f, false, 1, 0f).flap.isEmpty())
        assertTrue(pageEdgeFold(400f, 600f, false, 1, 80f).flap.isEmpty())
    }

    @Test fun completedTurnHasNoRemainingCurrentPageInBothAxesAndDirections() {
        listOf(false, true).forEach { vertical -> listOf(1, -1).forEach { direction ->
            val extent = if (vertical) 600f else 400f
            val fold = pageEdgeFold(400f, 600f, vertical, direction, -direction * extent)
            val points = fold.stationary.map { if (vertical) it.y else it.x }
            assertTrue(points.isEmpty() || points.max() - points.min() < .01f)
        } }
    }
}
