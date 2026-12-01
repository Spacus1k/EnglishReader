package app.wordpocket.feature.reader.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class ReaderCutoutTest {
    private val titles = Rect(20f, 8f, 340f, 72f)

    @Test fun noCutoutOrCutoutBelowHeaderDoesNotChangeTitles() {
        assertEquals(titles, safeReaderTitleBounds(titles, emptyList(), 8f))
        assertEquals(titles, safeReaderTitleBounds(titles, listOf(Rect(180f, 80f, 220f, 110f)), 8f))
    }

    @Test fun centeredCameraKeepsTitlesOnLeftWithoutMovingThemDown() {
        val result = safeReaderTitleBounds(titles, listOf(Rect(180f, 0f, 220f, 40f)), 8f)
        assertEquals(Rect(20f, 8f, 172f, 72f), result)
    }

    @Test fun cornerCameraUsesSpaceToItsRight() {
        assertEquals(Rect(68f, 8f, 340f, 72f), safeReaderTitleBounds(titles, listOf(Rect(0f, 0f, 60f, 40f)), 8f))
    }

    @Test fun multipleCutoutsUseWidestRemainingSpace() {
        val result = safeReaderTitleBounds(titles, listOf(Rect(0f, 0f, 60f, 40f), Rect(250f, 0f, 300f, 40f)), 8f)
        assertEquals(Rect(68f, 8f, 242f, 72f), result)
    }
}
