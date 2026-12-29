package io.github.radianceadm.music.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.radianceadm.music.App
import io.github.radianceadm.music.model.Source
import io.github.radianceadm.music.model.Track
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A playlist's songs put in order by hand, and taken out (radiance-music#1757). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = App::class, qualifiers = "w412dp-h892dp-xxhdpi")
class PlaylistOrderTest {
    @get:Rule val rule = createComposeRule()

    private fun songs() = App.instance.playlists.all.value.single().tracks.joinToString("") { it.title }

    @Test fun dragged() {
        val lists = App.instance.playlists
        val p = lists.create("Mix")!!
        "ABCDE".forEach { lists.add(p.uid, Track(Source.YOUTUBE, "s$it", "$it", "Artist")) }
        rule.setContent { RadianceTheme { PlaylistsPage(PaddingValues(), header = {}, opened = p.uid, onOpen = {}) } }
        rule.onNodeWithContentDescription("More for “Mix”").performClick()
        rule.onNodeWithText("Change the order").performClick()
        rule.waitForIdle()
        drag("A", rows = 2.2f)
        assertEquals("BCADE", songs())
        drag("E", rows = -3.2f)
        assertEquals("BECAD", songs())
        rule.onNodeWithContentDescription("Take “C” out").performClick()
        rule.waitForIdle()
        assertEquals("BEAD", songs())
    }

    private fun drag(song: String, rows: Float) {
        // a row is 56 dp: its 48 dp handle and 4 dp around
        rule.onNodeWithContentDescription("Move “$song”").performTouchInput { down(center) }
        val steps = 40
        repeat(steps) { rule.onNodeWithContentDescription("Move “$song”").performTouchInput { moveBy(Offset(0f, rows * 56f * density / steps)) } }
        rule.onNodeWithContentDescription("Move “$song”").performTouchInput { up() }
        rule.waitForIdle()
    }
}
