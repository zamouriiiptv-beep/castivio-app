package com.castivio.playback.media3

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.castivio.playback.api.FinalAddresses
import java.io.IOException

/**
 * A film's source that asks, after its first request, the address that request was redirected to: see [FinalAddresses].
 * Where that address is refused, it is forgotten and the request is made again at the address the film was given -- the
 * open loses one request, and waits as it always did.
 */
@OptIn(UnstableApi::class)
internal class FinalAddressDataSource(
    private val upstream: DataSource,
    private val finals: FinalAddresses,
) : DataSource by upstream {

    override fun open(dataSpec: DataSpec): Long {
        val asked = dataSpec.uri.toString()
        val final = finals.finalOf(asked)
        if (final != null) {
            try {
                return upstream.open(dataSpec.withUri(android.net.Uri.parse(final)))
            } catch (refused: IOException) {
                finals.refused(asked)
                runCatching { upstream.close() }
            }
        }
        val length = upstream.open(dataSpec)
        upstream.uri?.toString()?.let { finals.answered(asked, it) }
        return length
    }
}
