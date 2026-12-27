package fr.fredonne.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScoreLibraryMetaTest {

    @Test
    fun roundTripFavoritesFoldersAndSetlists() {
        val meta = ScoreLibraryMeta(
            favorites = setOf("s1", "s3"),
            folders = mapOf("s1" to "Harmonie", "s2" to "Chorale"),
            setlists = listOf(
                ConcertSetlist("set1", "Concert d'été\t2026", listOf("s3", "s1")),
            ),
        )
        val decoded = ScoreLibraryMeta.decode(meta.encode())
        assertEquals(meta, decoded)
        assertEquals(listOf("Chorale", "Harmonie"), decoded.allFolders())
    }

    @Test
    fun toggleAndFolderRemovalWorkCleanly() {
        val initial = ScoreLibraryMeta()
        val fav = initial.toggleFavorite("a").setFolder("a", "Travail")
        assertTrue("a" in fav.favorites)
        assertEquals("Travail", fav.folders["a"])
        val cleared = fav.toggleFavorite("a").setFolder("a", "  ")
        assertTrue(cleared.favorites.isEmpty())
        assertTrue(cleared.folders.isEmpty())
    }
}
