package com.nuvio.app.totaleclipse

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HouseholdServiceKeyTest {
    private val names = listOf("new", "old")

    @Test
    fun `the TVs' current field wins over the older one`() {
        assertEquals("b", householdServiceKey(listOf(mapOf("old" to "a", "new" to " b ")), names))
        assertEquals("a", householdServiceKey(listOf(mapOf("old" to "a", "new" to " ")), names))
    }

    @Test
    fun `a profile without a key uses the household's`() {
        assertEquals("main", householdServiceKey(listOf(emptyMap(), mapOf("new" to "main"), mapOf("new" to "kid")), names))
        assertEquals("own", householdServiceKey(listOf(mapOf("old" to "own"), mapOf("new" to "main")), names))
        assertNull(householdServiceKey(listOf(emptyMap(), mapOf("new" to "")), names))
    }
}
