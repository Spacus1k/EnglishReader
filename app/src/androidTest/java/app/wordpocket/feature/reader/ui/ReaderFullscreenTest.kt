package app.wordpocket.feature.reader.ui

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.library.epub.createReaderTestBook
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderFullscreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun expandHidesOnlyStatusBarReclaimsSpaceAndSurvivesRecreationAndResume() = withBook {
        waitForStatusBar(true)
        if (InstrumentationRegistry.getArguments().getString("cutoutRequired") == "true") {
            compose.runOnUiThread {
                assertTrue("Run this regression on a device with a real or emulated camera cutout",
                    (ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.displayCutout?.safeInsetTop ?: 0) > 0)
            }
        }
        val normalTop = compose.onNodeWithTag("reader-header").getUnclippedBoundsInRoot().top
        val normalPage = compose.onNodeWithTag("reader-page").getUnclippedBoundsInRoot()
        val normalHeight = normalPage.bottom - normalPage.top
        chooseFullscreen("Развернуть")
        waitForStatusBar(false)
        waitForPage()
        compose.waitUntil(5_000) { compose.onNodeWithTag("reader-header").getUnclippedBoundsInRoot().top < normalTop }
        compose.onNodeWithTag("reader-header").assertTopPositionInRootIsEqualTo(8.dp)
        compose.waitUntil(5_000) {
            val page = compose.onNodeWithTag("reader-page").getUnclippedBoundsInRoot()
            page.bottom - page.top > normalHeight
        }
        assertTitlesAvoidCutout()
        assertNavigationVisible()

        compose.activityRule.scenario.recreate()
        waitForPage()
        waitForStatusBar(false)
        compose.onNodeWithTag("reader-header").assertTopPositionInRootIsEqualTo(8.dp)
        assertTitlesAvoidCutout()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForStatusBar(false)
        assertNavigationVisible()

        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText("Разделы").performClick()
        compose.onNodeWithText("2. Second chapter").performClick()
        compose.onNodeWithTag("reader-chapter-title").assertTextEquals("2/2 · Second chapter")
        waitForPage()
        waitForStatusBar(false)
        chooseFullscreen("Свернуть")
        waitForStatusBar(true)
        assertNavigationVisible()
        chooseFullscreen("Развернуть")
        waitForStatusBar(false)
        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText("Библиотека").performClick()
        compose.onNodeWithTag("main-navigation").assertIsDisplayed()
        waitForStatusBar(true)
        compose.onNodeWithText("Продолжить чтение").performClick()
        waitForPage()
        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText("Развернуть").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("reader-menu").assertDoesNotExist()
        compose.onNodeWithTag("reader-header").assertIsDisplayed()
    }

    @Test fun leavingFullscreenBookWithBackRestoresStatusBar() = withBook {
        chooseFullscreen("Развернуть")
        waitForStatusBar(false)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Мои книги").assertIsDisplayed()
        waitForStatusBar(true)
        assertNavigationVisible()
    }

    private fun chooseFullscreen(label: String) {
        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithTag("reader-menu").assertDoesNotExist()
    }

    private fun waitForStatusBar(visible: Boolean) {
        compose.waitUntil(5_000) {
            var matches = false
            compose.runOnUiThread {
                matches = ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.statusBars()) == visible
            }
            matches
        }
    }

    private fun assertNavigationVisible() {
        compose.runOnUiThread {
            assertTrue(ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.navigationBars()) == true)
        }
    }

    private fun assertTitlesAvoidCutout() {
        val cutouts = mutableListOf<android.graphics.Rect>()
        var density = 1f
        compose.runOnUiThread {
            cutouts += ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.displayCutout?.boundingRects.orEmpty()
            density = compose.activity.resources.displayMetrics.density
        }
        listOf("reader-book-title", "reader-chapter-title", "reader-menu-button").forEach { tag ->
            val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            cutouts.forEach { cutout ->
                assertTrue("$tag must not overlap the camera cutout", bounds.right.value * density <= cutout.left ||
                    bounds.left.value * density >= cutout.right || bounds.top.value * density >= cutout.bottom ||
                    bounds.bottom.value * density <= cutout.top)
            }
        }
    }

    private fun waitForPage() {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun withBook(check: () -> Unit) {
        val store = (compose.activity.application as WordPocketApp).bookStore
        val file = createReaderTestBook(compose.activity, "Fullscreen ${java.util.UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        try {
            compose.onNodeWithText("Словарь").performClick()
            compose.onNodeWithText("Читать", useUnmergedTree = true).performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(row.title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Читать книгу").performClick()
            waitForPage()
            check()
        } finally {
            store.delete(row.id)
            file.delete()
        }
    }
}
