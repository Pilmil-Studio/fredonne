package fr.fredonne.app.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPromptTest {
    @Test
    fun nextCountIncrementsOnlyOnNewDayUpToMinDays() {
        assertEquals(1, ReviewPrompt.nextCount(0, Long.MIN_VALUE, 100L))
        assertEquals(1, ReviewPrompt.nextCount(1, 100L, 100L))
        assertEquals(2, ReviewPrompt.nextCount(1, 100L, 101L))
        assertEquals(5, ReviewPrompt.nextCount(5, 104L, 105L))
    }

    @Test
    fun eligibleRequiresPlayStoreDaysMilestoneAndNotDone() {
        assertTrue(ReviewPrompt.eligible(days = 5, milestoneReached = true, done = false, play = true))
        assertFalse(ReviewPrompt.eligible(days = 4, milestoneReached = true, done = false, play = true))
        assertFalse(ReviewPrompt.eligible(days = 5, milestoneReached = false, done = false, play = true))
        assertFalse(ReviewPrompt.eligible(days = 5, milestoneReached = true, done = true, play = true))
        assertFalse(ReviewPrompt.eligible(days = 5, milestoneReached = true, done = false, play = false))
    }
}
