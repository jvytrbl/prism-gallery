package com.example.amoledgallery.data.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.random.Random

class VaultStreamTest {
    private val key = Random(1).nextBytes(32)
    private val prefix = Random(2).nextBytes(VaultStream.PREFIX_BYTES)
    private val header = "PGV1-test-header".toByteArray()

    private fun seal(plain: ByteArray): ByteArray = ByteArrayOutputStream().also {
        VaultStream.encrypt(ByteArrayInputStream(plain), it, key, prefix, header)
    }.toByteArray()

    private fun open(sealed: ByteArray, header: ByteArray = this.header, key: ByteArray = this.key): ByteArray =
        ByteArrayOutputStream().also { VaultStream.decrypt(ByteArrayInputStream(sealed), it, key, prefix, header) }.toByteArray()

    private fun fails(block: () -> Unit): Boolean = try { block(); false } catch (e: IOException) { true }

    @Test
    fun roundTripsEverySizeAroundTheChunkBorder() {
        val c = VaultStream.CHUNK
        for (size in listOf(0, 1, 15, c - 1, c, c + 1, 2 * c, 3 * c + 777)) {
            val plain = Random(size).nextBytes(size)
            assertArrayEquals("size $size", plain, open(seal(plain)))
        }
    }

    @Test
    fun aChangedByteIsRefused() {
        val sealed = seal(Random(3).nextBytes(150_000))
        for (position in listOf(0, 70_000, sealed.size - 1)) {
            val tampered = sealed.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertTrue("byte $position", fails { open(tampered) })
        }
    }

    @Test
    fun aCutOffOrReorderedFileIsRefused() {
        val c = VaultStream.CHUNK + 16
        val sealed = seal(Random(4).nextBytes(3 * VaultStream.CHUNK + 10))
        // Dropping the last chunk leaves a full chunk that wasn't sealed as the last one.
        assertTrue(fails { open(sealed.copyOf(3 * c)) })
        // Swapping the first two chunks breaks their numbering.
        val swapped = sealed.copyOfRange(c, 2 * c) + sealed.copyOfRange(0, c) + sealed.copyOfRange(2 * c, sealed.size)
        assertTrue(fails { open(swapped) })
        assertTrue(fails { open(ByteArray(5)) })
    }

    @Test
    fun anotherHeaderOrKeyIsRefused() {
        val sealed = seal("hello".toByteArray())
        assertTrue(fails { open(sealed, header = "PGV1-other".toByteArray()) })
        assertTrue(fails { open(sealed, key = Random(9).nextBytes(32)) })
        assertFalse(fails { open(sealed) })
    }

    @Test
    fun theContentDoesNotShowThrough() {
        val plain = ByteArray(10_000) { 'A'.code.toByte() }
        val sealed = seal(plain)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("AAAAAAAA"))
    }
}
