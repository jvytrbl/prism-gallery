package com.example.amoledgallery.data.vault

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom

/**
 * One encrypted file: a header (magic, the wrapped data key with its IV, the nonce prefix) followed by the
 * [VaultStream] chunks, with the whole header bound to every chunk. Writes go to a temporary file that is renamed
 * at the end, so a crash never leaves half a file under the real name.
 */
object VaultFile {
    private val MAGIC = "PGV1".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()

    fun write(target: File, input: InputStream) {
        val dataKey = ByteArray(32).also(random::nextBytes)
        val prefix = ByteArray(VaultStream.PREFIX_BYTES).also(random::nextBytes)
        val (iv, wrapped) = VaultKeys.wrap(dataKey)
        val header = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                write(MAGIC)
                writeByte(iv.size); write(iv)
                writeShort(wrapped.size); write(wrapped)
                write(prefix)
            }
        }.toByteArray()
        val temp = File(target.parentFile, target.name + ".part")
        try {
            temp.outputStream().buffered(256 * 1024).use { out ->
                out.write(header)
                VaultStream.encrypt(input, out, dataKey, prefix, header)
            }
            if (!temp.renameTo(target)) throw IOException("could not store the locked file")
        } finally {
            dataKey.fill(0)
            temp.delete()
        }
    }

    fun read(source: File, output: OutputStream) {
        source.inputStream().buffered(256 * 1024).use { input ->
            val magic = VaultStream.readExactly(input, 4)
            if (!magic.contentEquals(MAGIC)) throw IOException("not a locked file")
            val ivLength = VaultStream.readExactly(input, 1)[0].toInt() and 0xFF
            val iv = VaultStream.readExactly(input, ivLength)
            val lengthBytes = VaultStream.readExactly(input, 2)
            val wrappedLength = ((lengthBytes[0].toInt() and 0xFF) shl 8) or (lengthBytes[1].toInt() and 0xFF)
            val wrapped = VaultStream.readExactly(input, wrappedLength)
            val prefix = VaultStream.readExactly(input, VaultStream.PREFIX_BYTES)
            val header = MAGIC + byteArrayOf(ivLength.toByte()) + iv + lengthBytes + wrapped + prefix
            val dataKey = VaultKeys.unwrap(iv, wrapped)
            try {
                VaultStream.decrypt(input, output, dataKey, prefix, header)
            } finally {
                dataKey.fill(0)
            }
        }
    }

    fun readBytes(source: File): ByteArray = ByteArrayOutputStream().also { read(source, it) }.toByteArray()
}
