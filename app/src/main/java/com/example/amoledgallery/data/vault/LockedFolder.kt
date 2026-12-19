package com.example.amoledgallery.data.vault

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Immutable
import com.example.amoledgallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

/** A file in the locked folder; what is needed to show it and to put it back where it came from. */
@Immutable
data class LockedEntry(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    /** When it was taken (ms), for sorting and to give the restored copy its date back. */
    val dateTakenMs: Long,
    /** Where it lived (e.g. DCIM/Camera/), so moving it back puts it there again. */
    val relativePath: String,
    val isVideo: Boolean,
    val durationMs: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", displayName).put("mime", mimeType).put("size", size)
        .put("taken", dateTakenMs).put("path", relativePath).put("video", isVideo).put("duration", durationMs)

    companion object {
        fun fromJson(o: JSONObject) = LockedEntry(
            id = o.getString("id"), displayName = o.optString("name"), mimeType = o.optString("mime"),
            size = o.optLong("size"), dateTakenMs = o.optLong("taken"), relativePath = o.optString("path"),
            isVideo = o.optBoolean("video"), durationMs = o.optLong("duration"),
        )
    }
}

/**
 * The locked folder: photos and videos encrypted in the app's private storage (files/locked/), each with its own
 * key wrapped by the Keystore master key ([VaultFile]). The list of files (names, dates, original folders) is
 * itself an encrypted file, so nothing about the content is readable on disk. Opened files are decrypted into a
 * private cache folder that [closeAll] empties when the folder locks again.
 *
 * Not backed up (see the backup rules): the master key can't leave the phone, so a backup couldn't be opened anyway.
 */
class LockedFolder(private val context: Context) {

    private val dir = File(context.filesDir, "locked").apply { mkdirs() }
    private val openDir get() = File(context.cacheDir, "locked_open").apply { mkdirs() }
    private val indexFile get() = File(dir, "index.pgv")
    private val lock = Mutex()

    private fun contentFile(id: String) = File(dir, "$id.pgv")
    private fun thumbFile(id: String) = File(dir, "$id.thumb.pgv")

    suspend fun list(): List<LockedEntry> = withContext(Dispatchers.IO) { lock.withLock { readIndex() } }

    private fun readIndex(): List<LockedEntry> {
        if (!indexFile.exists()) return emptyList()
        val json = JSONArray(String(VaultFile.readBytes(indexFile), Charsets.UTF_8))
        return List(json.length()) { LockedEntry.fromJson(json.getJSONObject(it)) }.sortedByDescending { it.dateTakenMs }
    }

    private fun writeIndex(entries: List<LockedEntry>) {
        val json = JSONArray().apply { entries.forEach { put(it.toJson()) } }.toString().toByteArray(Charsets.UTF_8)
        VaultFile.write(indexFile, ByteArrayInputStream(json))
    }

    /**
     * Encrypts a copy of [item] into the folder (with a small encrypted thumbnail) and lists it. The original is
     * left alone; deleting it is the caller's job, once the user has confirmed.
     */
    suspend fun add(item: MediaItem): LockedEntry = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val resolver = context.contentResolver
        try {
            resolver.openInputStream(item.uri)?.use { VaultFile.write(contentFile(id), it) } ?: throw IOException("cannot read ${item.displayName}")
            runCatching {
                val thumb = resolver.loadThumbnail(item.uri, Size(THUMB_PX, THUMB_PX), null)
                val bytes = ByteArrayOutputStream().also { thumb.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                thumb.recycle()
                VaultFile.write(thumbFile(id), ByteArrayInputStream(bytes))
            }
            val entry = LockedEntry(
                id = id,
                displayName = item.displayName.ifBlank { "locked_$id" },
                mimeType = item.mimeType.ifBlank { if (item.isVideo) "video/mp4" else "image/jpeg" },
                size = contentFile(id).length(),
                dateTakenMs = item.date * 1000,
                relativePath = item.relativePath,
                isVideo = item.isVideo,
                durationMs = item.durationMs,
            )
            lock.withLock { writeIndex(readIndex() + entry) }
            entry
        } catch (e: Exception) {
            contentFile(id).delete()
            thumbFile(id).delete()
            throw e
        }
    }

    suspend fun thumbnail(entry: LockedEntry): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = VaultFile.readBytes(thumbFile(entry.id))
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    /** Decrypts [entry] into the private cache for viewing or playing; [closeAll] removes it again. */
    suspend fun open(entry: LockedEntry): File = withContext(Dispatchers.IO) {
        val extension = entry.displayName.substringAfterLast('.', if (entry.isVideo) "mp4" else "jpg")
        val target = File(openDir, "${entry.id}.$extension")
        if (!target.exists()) {
            val temp = File(openDir, "${entry.id}.part")
            try {
                temp.outputStream().buffered(256 * 1024).use { VaultFile.read(contentFile(entry.id), it) }
                if (!temp.renameTo(target)) throw IOException("could not open the locked file")
            } finally {
                temp.delete()
            }
        }
        target
    }

    /** Removes every decrypted copy (when the folder locks, or the app goes to the background). */
    fun closeAll() {
        runCatching { File(context.cacheDir, "locked_open").listFiles()?.forEach { it.delete() } }
    }

    /**
     * Unlock & move back: decrypts [entry] into the gallery again (its old folder where Android allows it, with its
     * name and date), then removes it from the locked folder. Returns the new uri.
     */
    suspend fun restore(entry: LockedEntry): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val collection = if (entry.isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val allowed = if (entry.isVideo) listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_PICTURES)
        else listOf(Environment.DIRECTORY_DCIM, Environment.DIRECTORY_PICTURES)
        val clean = entry.relativePath.trim('/')
        val path = if (clean.isNotEmpty() && allowed.any { it.equals(clean.substringBefore('/'), ignoreCase = true) }) "$clean/"
        else (if (entry.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, entry.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, entry.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            if (entry.dateTakenMs > 0) put(MediaStore.MediaColumns.DATE_TAKEN, entry.dateTakenMs)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { VaultFile.read(contentFile(entry.id), it) } ?: throw IOException("no output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        remove(entry)
        uri
    }

    /** Deletes [entry] from the locked folder for good. */
    suspend fun delete(entry: LockedEntry) = withContext(Dispatchers.IO) { remove(entry) }

    private suspend fun remove(entry: LockedEntry) {
        lock.withLock { writeIndex(readIndex().filterNot { it.id == entry.id }) }
        contentFile(entry.id).delete()
        thumbFile(entry.id).delete()
        openDir.listFiles { f -> f.name.startsWith(entry.id) }?.forEach { it.delete() }
    }

    private companion object {
        const val THUMB_PX = 320
    }
}
