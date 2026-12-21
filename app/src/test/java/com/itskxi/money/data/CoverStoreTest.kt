package com.itskxi.money.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverStoreTest {

    @Test
    fun sampleSizeKeepsLongerSideAtLeastTheTarget() {
        assertEquals(1, sampleSizeFor(1000, 600, 1280))
        assertEquals(1, sampleSizeFor(2559, 1000, 1280))
        assertEquals(2, sampleSizeFor(2560, 1440, 1280))
        assertEquals(2, sampleSizeFor(3000, 4000, 1280))
        assertEquals(4, sampleSizeFor(6000, 8000, 1280))
    }
}
