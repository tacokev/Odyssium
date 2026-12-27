package com.skintclub.odyssey.club

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClubLinksTest {
    @Test
    fun `club links`() {
        val id = "a354W0000046V5fQAE"
        val grouping = "a31Uh0000035T2rIAE"
        assertEquals(ClubLink.Content(id), parseClubLink("https://app.adventuresinodyssey.com/content/$id"))
        assertEquals(
            ClubLink.Content(id, grouping),
            parseClubLink("app.adventuresinodyssey.com/contentGroup/$grouping/content/$id"),
        )
        assertEquals(ClubLink.Grouping(grouping), parseClubLink("https://app.adventuresinodyssey.com/contentGroup/$grouping"))
        assertNull(parseClubLink("https://example.com/content/$id"))
    }
}
