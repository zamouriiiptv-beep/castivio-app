package com.castivio.playback.api

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileEndsTest {

    private val w = FileEnds.WINDOW
    private val film = ByteArray(5 * w) { (it * 31 + 7).toByte() }

    private fun FileEnds.reads(from: Int, to: Int, chunk: Int = 7_001) {
        var at = from
        while (at < to) {
            val n = minOf(chunk, to - at)
            read(at.toLong(), film, at, n)
            at += n
        }
    }

    @Test
    fun `the start and the end read in pieces make both windows`() {
        val ends = FileEnds()
        ends.sized(film.size.toLong())
        ends.reads(0, w + 100)
        assertFalse(ends.complete)
        ends.reads(film.size - 2 * w, film.size)

        assertTrue(ends.complete)
        assertArrayEquals(film.copyOfRange(0, w), ends.head())
        assertArrayEquals(film.copyOfRange(film.size - w, film.size), ends.tail())
    }

    @Test
    fun `a film whose end was never read has no hash`() {
        val ends = FileEnds()
        ends.sized(film.size.toLong())
        ends.reads(0, 3 * w)

        assertFalse(ends.complete)
        assertNull(ends.head())
    }

    @Test
    fun `nothing is kept before the size is known`() {
        val ends = FileEnds()
        ends.reads(0, w)
        ends.sized(film.size.toLong())
        ends.reads(film.size - w, film.size)

        assertFalse(ends.complete)
    }

    @Test
    fun `a different size is another file and starts again`() {
        val ends = FileEnds()
        ends.sized(film.size.toLong())
        ends.reads(0, w)
        ends.reads(film.size - w, film.size)
        assertTrue(ends.complete)

        ends.sized(film.size.toLong() + 1)
        assertFalse(ends.complete)
    }

    @Test
    fun `a file under two windows has none`() {
        val ends = FileEnds()
        ends.sized((2L * w) - 1)
        ends.read(0, ByteArray(2 * w), 0, 2 * w - 1)
        assertFalse(ends.complete)
    }
}
