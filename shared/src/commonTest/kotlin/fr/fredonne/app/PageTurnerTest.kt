package fr.fredonne.app

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageTurnerTest {

    @Test
    fun pageUpAndPageDownAlwaysMapEvenWhenArrowsDisabled() {
        assertEquals(
            PageTurnDirection.NEXT,
            pageTurnDirectionForKey(Key.PageDown, allowArrows = false),
        )
        assertEquals(
            PageTurnDirection.PREVIOUS,
            pageTurnDirectionForKey(Key.PageUp, allowArrows = false),
        )
    }

    @Test
    fun arrowKeysMapOnlyWhenAllowed() {
        assertNull(pageTurnDirectionForKey(Key.DirectionDown, allowArrows = false))
        assertNull(pageTurnDirectionForKey(Key.DirectionUp, allowArrows = false))
        assertNull(pageTurnDirectionForKey(Key.DirectionRight, allowArrows = false))
        assertNull(pageTurnDirectionForKey(Key.DirectionLeft, allowArrows = false))

        assertEquals(
            PageTurnDirection.NEXT,
            pageTurnDirectionForKey(Key.DirectionDown, allowArrows = true),
        )
        assertEquals(
            PageTurnDirection.NEXT,
            pageTurnDirectionForKey(Key.DirectionRight, allowArrows = true),
        )
        assertEquals(
            PageTurnDirection.PREVIOUS,
            pageTurnDirectionForKey(Key.DirectionUp, allowArrows = true),
        )
        assertEquals(
            PageTurnDirection.PREVIOUS,
            pageTurnDirectionForKey(Key.DirectionLeft, allowArrows = true),
        )
    }

    @Test
    fun unrelatedKeysAreIgnored() {
        assertNull(pageTurnDirectionForKey(Key.Spacebar, allowArrows = true))
        assertNull(pageTurnDirectionForKey(Key.Enter, allowArrows = true))
        assertNull(pageTurnDirectionForKey(Key.A, allowArrows = true))
    }

    @Test
    fun computeTargetAlignsOnSystemsWithOneSystemOverlap() {
        // 4 systèmes de 150 px visibles sur 600 px, 10 systèmes au total (maxScroll = 900).
        val firstTurn = computePageTurnTargetPx(
            currentScrollPx = 0,
            maxScrollPx = 900,
            viewportHeightPx = 600f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.NEXT,
        )
        assertEquals(450, firstTurn)

        val secondTurn = computePageTurnTargetPx(
            currentScrollPx = firstTurn,
            maxScrollPx = 900,
            viewportHeightPx = 600f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.NEXT,
        )
        assertEquals(900, secondTurn)

        val backOne = computePageTurnTargetPx(
            currentScrollPx = 900,
            maxScrollPx = 900,
            viewportHeightPx = 600f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.PREVIOUS,
        )
        assertEquals(450, backOne)

        val backStart = computePageTurnTargetPx(
            currentScrollPx = backOne,
            maxScrollPx = 900,
            viewportHeightPx = 600f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.PREVIOUS,
        )
        assertEquals(0, backStart)
    }

    @Test
    fun computeTargetAdvancesEvenFromManualMidSystemScroll() {
        // 1.6 systèmes visibles : avance d'au moins 1 système, sans jamais rester bloqué.
        val next = computePageTurnTargetPx(
            currentScrollPx = 200,
            maxScrollPx = 900,
            viewportHeightPx = 240f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.NEXT,
        )
        assertEquals(300, next)

        val prev = computePageTurnTargetPx(
            currentScrollPx = 200,
            maxScrollPx = 900,
            viewportHeightPx = 240f,
            systemHeightPx = 150f,
            contentTopPx = 0f,
            systemCount = 10,
            direction = PageTurnDirection.PREVIOUS,
        )
        assertEquals(150, prev)
    }

    @Test
    fun computeTargetHandlesShortScoreAndTallSystems() {
        // Partition courte sans défilement.
        assertEquals(
            0,
            computePageTurnTargetPx(
                currentScrollPx = 0,
                maxScrollPx = 0,
                viewportHeightPx = 600f,
                systemHeightPx = 150f,
                contentTopPx = 40f,
                systemCount = 2,
                direction = PageTurnDirection.NEXT,
            ),
        )

        // Système plus haut que l'écran : avance de 85 % de la vue.
        assertEquals(
            85,
            computePageTurnTargetPx(
                currentScrollPx = 0,
                maxScrollPx = 200,
                viewportHeightPx = 100f,
                systemHeightPx = 160f,
                contentTopPx = 0f,
                systemCount = 3,
                direction = PageTurnDirection.NEXT,
            ),
        )
    }
}
