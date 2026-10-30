package com.sangeet.music.collection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `hero` and `byId` live in the same singleton's initializer, so a declaration
 * order slip used to throw out of `<clinit>` and kill the Albums page outright.
 */
class ChartCollectionsTest {

    @Test
    fun `object initializes without touching an unassigned index`() {
        assertNotNull(ChartCollections.hero)
        assertEquals(ChartCollections.all.first(), ChartCollections.hero)
    }

    @Test
    fun `hero is reachable through byId`() {
        assertSame(ChartCollections.hero, ChartCollections.byId(ChartCollections.hero.id))
    }

    @Test
    fun `every group advertised on the albums page resolves`() {
        CollectionGroup.entries.forEach { group ->
            assertNotNull("group $group has no collections", ChartCollections.inGroup(group).firstOrNull())
        }
    }

    @Test
    fun `ids are unique`() {
        assertEquals(ChartCollections.all.size, ChartCollections.all.map { it.id }.distinct().size)
    }

    /**
     * A search page yields ~15 songs, so a card can only be as deep as the queries
     * behind it. Short lists are what made every collection read as a handful of tracks.
     */
    @Test
    fun `every collection carries enough queries to fill itself`() {
        ChartCollections.all.forEach { collection ->
            assertTrue(
                "${collection.id} has ${collection.queries.size} queries",
                collection.queries.size >= 3
            )
            assertTrue(
                "${collection.id} asks for ${collection.targetTracks} from ${collection.queries.size} queries",
                collection.targetTracks <= collection.queries.size * 15
            )
            assertEquals(
                "${collection.id} repeats a query",
                collection.queries.size,
                collection.queries.distinct().size
            )
        }
    }
}
