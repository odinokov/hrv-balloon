package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PixelFontTest {
    private fun rows(s: String): List<String> {
        val g = Array(6) { CharArray(4) { '0' } }
        PixelFont.draw(0, 0, s, 1) { x, y, _ -> g[y][x] = '1' }
        return g.map { String(it) }
    }

    @Test fun percentIsTwoBlocksJoinedByADiagonal() {
        assertEquals(listOf("1100", "1101", "0010", "0100", "1011", "0011"), rows("%"))
        assertNotEquals(rows("/"), rows("%"))
    }
}
