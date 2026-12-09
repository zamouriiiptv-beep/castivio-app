package com.castivio.playback.media3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.castivio.playback.api.FileEnds

/**
 * Passes a film's reads through unchanged and keeps the bytes of them that fall in its first or last 64 KiB -- see
 * [FileEnds]. Only the film's own address is watched; nothing is asked for that the player did not ask for.
 */
@OptIn(UnstableApi::class)
internal class FileEndsDataSource(
    private val upstream: DataSource,
    private val ends: FileEnds,
    private val filmUrl: String,
) : DataSource by upstream {

    /** Where in the film the next byte read is, or -1 while this read is not of the film. */
    private var position = -1L

    override fun open(dataSpec: DataSpec): Long {
        val length = upstream.open(dataSpec)
        position = -1L
        if (dataSpec.uri.toString() == filmUrl) {
            val total = totalOf(upstream.responseHeaders)
                ?: length.takeIf { dataSpec.position == 0L && it != C.LENGTH_UNSET.toLong() }
            if (total != null) {
                ends.sized(total)
                position = dataSpec.position
            }
        }
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read > 0 && position >= 0) {
            ends.read(position, buffer, offset, read)
            position += read
        }
        return read
    }

    private companion object {
        /** The whole size from `Content-Range: bytes 0-99/12345`, or null where there is none or it says `*`. */
        fun totalOf(headers: Map<String, List<String>>): Long? {
            val range = headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }?.value?.firstOrNull()
            return range?.substringAfterLast('/', "")?.trim()?.toLongOrNull()?.takeIf { it > 0 }
        }
    }
}
