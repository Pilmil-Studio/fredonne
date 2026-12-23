package fr.fredonne.app

import fr.fredonne.core.music.Instruments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StartActionTest {

    @Test
    fun seulL_exempleContientDesNotes() {
        StartAction.entries.forEach { action ->
            val state = startEditorState(action, Instruments.CLARINET_BB)
            assertEquals(action == StartAction.SAMPLE, state.melody.measures.any { it.events.isNotEmpty() }, action.name)
            assertEquals(Instruments.CLARINET_BB, state.instrument, action.name)
        }
    }

    @Test
    fun partitionVide_curseurAuDebut() {
        val state = startEditorState(StartAction.PLAY, null)
        assertEquals(0, state.cursorMeasure)
        assertEquals(0, state.cursorEventIndex)
        assertNull(state.instrument)
    }

}
