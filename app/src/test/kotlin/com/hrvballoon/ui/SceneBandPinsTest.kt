package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * Pins of the static scene at progress 0: everything outside the forest band and the grass line stays as in 2.14, and
 * so do the clouds and lone stars, which continue the scene's random stream after the landscape.
 */
class SceneBandPinsTest {
    /** The landscape layer before the dusk tint: 0 is sky, otherwise ARGB. */
    private fun PixelScene.landscape() = PixelScene::class.java.getDeclaredField("background").apply { isAccessible = true }.get(this) as IntArray

    /** CRC32 of the big-endian ARGB ints of [rows], row-major (the same bytes the harness hashes in Python). */
    private fun crc(px: IntArray, w: Int, rows: Iterable<Int>): Long {
        val buf = ByteBuffer.allocate(4 * w * rows.count())
        for (y in rows) for (x in 0 until w) buf.putInt(px[y * w + x])
        return CRC32().apply { update(buf.array()) }.value
    }

    /** w, h, seed, first row of the band (12 above the highest ridge point), CRC32 outside the band and the grass line. */
    private val cases = listOf(
        listOf(160, 284, 7, 200, 0x30437012L), listOf(160, 284, 42, 197, 0x023CA07CL),
        listOf(180, 400, 7, 286, 0x32D80854L), listOf(180, 400, 42, 282, 0x5B73DAA8L),
    )

    @Test fun rowsOutsideTheBandAndTheGrassLineStayAsIn214() {
        for ((w, h, seed, bandTop, hash) in cases.map { c -> c.map { it.toLong() } }) {
            val scene = PixelScene(w.toInt(), h.toInt(), seed)
            val rows = (0 until bandTop.toInt()) + (scene.groundY + 1 until h.toInt())
            assertEquals("${w}x$h seed $seed", hash, crc(scene.landscape(), w.toInt(), rows))
        }
    }

    private fun PixelScene.stars() = (PixelScene::class.java.getDeclaredField("skyStars").apply { isAccessible = true }.get(this) as List<*>)
        .joinToString(" ") { (it as IntArray).joinToString(",") }

    @Test fun cloudsAndLoneStarsOfSeed7StayWhereTheyWere() {
        val s160 = PixelScene(160, 284, 7)
        assertEquals(
            "89.71728611167013,38 26.02512477721848,66 7.009712946886406,106 91.54438249576239,128 64.91803168112143,42 41.83644668923947,72 89.07420090514958,95 74.1337272640183,129",
            s160.clouds.joinToString(" ") { "${it.x0},${it.y0}" })
        assertEquals("37,36,2393,1628 102,36,1576,37 27,60,2415,1955 6,50,2638,1071 30,103,2054,2711 136,61,2076,1013 116,66,2233,1266 73,67,2641,653 45,82,2590,1875 20,34,2761,1698 31,49,1814,2779 52,104,2229,2646 100,74,3311,1064 90,31,2508,2072", s160.stars())
        val s180 = PixelScene(180, 400, 7)
        assertEquals(
            "141.03066304088827,55 129.0706516282164,105 177.5367171868885,135 227.1690604573893,194 120.01084351104522,59 139.3462523306863,94 176.39529998907878,149 221.4196441467066,178",
            s180.clouds.joinToString(" ") { "${it.x0},${it.y0}" })
        assertEquals("54,69,2347,1647 44,37,1658,1623 33,90,1876,611 93,82,3273,3008 7,142,3406,2989 155,136,2614,1605 55,32,3411,1101 81,140,2225,904 83,101,3269,736 37,74,2684,33 67,120,3489,3147 6,38,2639,2449 142,22,2020,622 107,133,3216,3410", s180.stars())
    }

    /** The whole layer equals the sunlit-edge forest sketch (rnd/tree-sketches/sunlit_edge.py through its harness), hashed the same way. */
    @Test fun theWholeLayerIsTheSunlitEdgeSketch() {
        val expected = listOf(0x49492C3DL, 0xFCB4BE3DL, 0xB743ADDFL, 0x20A00FBFL)
        for ((c, hash) in cases.zip(expected)) {
            val (w, h, seed) = c
            val scene = PixelScene(w.toInt(), h.toInt(), seed.toLong())
            assertEquals("${w}x$h seed $seed", hash, crc(scene.landscape(), w.toInt(), 0 until h.toInt()))
        }
    }
}
