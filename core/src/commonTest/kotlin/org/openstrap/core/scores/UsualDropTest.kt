package org.openstrap.core.scores

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UsualDropTest {
    @Test fun `usual drop is a median once there are three`() {
        assertNull(UsualDrop.of(listOf(20, 30)))
        assertEquals(25, UsualDrop.of(listOf(20, 25, 40)))
        assertEquals(23, UsualDrop.of(listOf(20, 25, 21, 40)))
        // Only the latest ten count.
        assertEquals(10, UsualDrop.of(List(10) { 10 } + List(10) { 50 }))
    }
}
