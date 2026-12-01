package app.wordpocket.feature.reader.pagination

import org.junit.Assert.*
import org.junit.Test

class PageFoldTest {
    @Test fun foldedCornerIsExactlyAtFingerInBothOrientations() {
        val corner = FoldPoint(400f, 600f)
        listOf(FoldPoint(100f, 500f), FoldPoint(300f, 100f), FoldPoint(-300f, 500f)).forEach { finger ->
            val fold = pageFold(400f, 600f, corner, finger)
            assertTrue(fold.flap.any { kotlin.math.abs(it.x - finger.x) < .01f && kotlin.math.abs(it.y - finger.y) < .01f })
            assertTrue(fold.crease.size >= 2)
        }
    }
    @Test fun untouchedPageIsNotFolded() {
        val corner = FoldPoint(400f, 600f)
        val fold = pageFold(400f, 600f, corner, corner)
        assertEquals(4, fold.stationary.size)
        assertTrue(fold.flap.isEmpty())
    }
    @Test fun previousPageCornerFollowsFinger() {
        val finger = FoldPoint(300f, 200f)
        assertTrue(pageFold(400f, 600f, FoldPoint(0f, 0f), finger).flap.contains(finger))
    }
    @Test fun volumeKeysHaveIndependentFixedDirections() {
        assertEquals(1, volumePageDirection(25))
        assertEquals(-1, volumePageDirection(24))
        assertNull(volumePageDirection(4))
    }
}
