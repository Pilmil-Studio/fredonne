package fr.fredonne.app

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageTurnerTest {

    @Test
    fun pageUpAndPageDownAlwaysWorkAndSupportSwap() {
        assertEquals(PageTurnDirection.NEXT, pageTurnDirectionForKey(Key.PageDown, allowArrows = false))
        assertEquals(PageTurnDirection.PREVIOUS, pageTurnDirectionForKey(Key.PageUp, allowArrows = false))
        assertEquals(PageTurnDirection.PREVIOUS, pageTurnDirectionForKey(Key.PageDown, allowArrows = false, swapDirection = true))
        assertEquals(PageTurnDirection.NEXT, pageTurnDirectionForKey(Key.PageUp, allowArrows = false, swapDirection = true))
    }

    @Test
    fun volumeKeysOnlyWhenEnabled() {
        assertNull(pageTurnDirectionForKey(Key.VolumeDown, allowArrows = true, allowVolumeKeys = false))
        assertEquals(PageTurnDirection.NEXT, pageTurnDirectionForKey(Key.VolumeDown, allowArrows = false, allowVolumeKeys = true))
        assertEquals(PageTurnDirection.PREVIOUS, pageTurnDirectionForKey(Key.VolumeUp, allowArrows = false, allowVolumeKeys = true))
    }

    @Test
    fun playPauseAndNextModeMapsLeftPedalAndSpace() {
        val cfg = PedalConfig(mode = PedalActionMode.PLAY_PAUSE_AND_NEXT)
        assertEquals(PedalAction.TogglePlayPause, pedalActionForKey(Key.PageUp, allowArrows = false, config = cfg))
        assertEquals(PedalAction.NextPage, pedalActionForKey(Key.PageDown, allowArrows = false, config = cfg))
        assertEquals(PedalAction.TogglePlayPause, pedalActionForKey(Key.Spacebar, allowArrows = false, config = cfg))
    }

    @Test
    fun computePageTurnAlignsWithOverlapAndHalfPageScrollsHalfViewport() {
        assertEquals(
            450,
            computePageTurnTargetPx(
                currentScrollPx = 0,
                maxScrollPx = 900,
                viewportHeightPx = 600f,
                systemHeightPx = 150f,
                contentTopPx = 0f,
                systemCount = 10,
                direction = PageTurnDirection.NEXT,
            ),
        )
        assertEquals(
            312,
            computeHalfPageTurnTargetPx(
                currentScrollPx = 0,
                maxScrollPx = 1000,
                viewportHeightPx = 600f,
                direction = PageTurnDirection.NEXT,
            ),
        )
        assertEquals(
            0,
            computeHalfPageTurnTargetPx(
                currentScrollPx = 200,
                maxScrollPx = 1000,
                viewportHeightPx = 600f,
                direction = PageTurnDirection.PREVIOUS,
            ),
        )
    }
}
