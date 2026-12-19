package com.example.amoledgallery.data.vault

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Streaming encryption of one locked file with its own 256-bit data key: the content is cut into 64 KiB chunks,
 * each sealed with AES-GCM under a nonce made of a random per-file prefix, the chunk number and a "last chunk" flag,
 * with the file's header as associated data. So a changed byte, swapped or dropped chunks, a cut-off end or a header
 * from another file all fail to decrypt, and neither side ever holds more than one chunk in memory (videos can be
 * gigabytes). Pure javax.crypto, so it is tested on the JVM; wrapping the data key with the Keystore lives in [VaultKeys].
 */
object VaultStream {
    const val CHUNK = 64 * 1024
    private const val TAG_BYTES = 16
    const val PREFIX_BYTES = 7

    /** Encrypts all of [input] to [output]. [header] is written by the caller already and bound to every chunk. */
    fun encrypt(input: InputStream, output: OutputStream, dataKey: ByteArray, prefix: ByteArray, header: ByteArray) {
        require(dataKey.size == 32 && prefix.size == PREFIX_BYTES)
        val key = SecretKeySpec(dataKey, "AES")
        var current = ByteArray(CHUNK)
        var currentLength = readFully(input, current)
        var counter = 0
        while (true) {
            // Look one chunk ahead: only then is it known whether the current one is the last.
            val next = ByteArray(CHUNK)
            val nextLength = if (currentLength == CHUNK) readFully(input, next) else 0
            val last = nextLength == 0
            output.write(seal(key, prefix, counter, last, header, current, currentLength))
            if (last) break
            current = next
            currentLength = nextLength
            counter++
        }
    }

    /** Decrypts what [encrypt] wrote (the part after the header) to [output]; throws if anything was changed. */
    fun decrypt(input: InputStream, output: OutputStream, dataKey: ByteArray, prefix: ByteArray, header: ByteArray) {
        require(dataKey.size == 32 && prefix.size == PREFIX_BYTES)
        val key = SecretKeySpec(dataKey, "AES")
        val sealedSize = CHUNK + TAG_BYTES
        var current = ByteArray(sealedSize)
        var currentLength = readFully(input, current)
        if (currentLength < TAG_BYTES) throw IOException("locked file is cut off")
        var counter = 0
        while (true) {
            val next = ByteArray(sealedSize)
            val nextLength = if (currentLength == sealedSize) readFully(input, next) else 0
            val last = nextLength == 0
            if (!last && nextLength < TAG_BYTES) throw IOException("locked file is cut off")
            output.write(open(key, prefix, counter, last, header, current, currentLength))
            if (last) break
            current = next
            currentLength = nextLength
            counter++
        }
    }

    private fun nonce(prefix: ByteArray, counter: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(counter).put(if (last) 1 else 0).array()

    private fun seal(key: SecretKeySpec, prefix: ByteArray, counter: Int, last: Boolean, header: ByteArray, data: ByteArray, length: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, counter, last)))
        cipher.updateAAD(header)
        return cipher.doFinal(data, 0, length)
    }

    private fun open(key: SecretKeySpec, prefix: ByteArray, counter: Int, last: Boolean, header: ByteArray, data: ByteArray, length: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, counter, last)))
        cipher.updateAAD(header)
        return try {
            cipher.doFinal(data, 0, length)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw IOException("locked file was changed or is damaged", e)
        }
    }

    /** Reads until [buffer] is full or the stream ends; returns how many bytes were read. */
    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = input.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /** Reads exactly [n] bytes or throws. */
    fun readExactly(input: InputStream, n: Int): ByteArray {
        val bytes = ByteArray(n)
        if (readFully(input, bytes) != n) throw EOFException("locked file header is cut off")
        return bytes
    }
}
