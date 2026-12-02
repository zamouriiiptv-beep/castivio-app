package com.castivio.data.subtitles

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** The device's address and key, which the portal asks every device route for. Bound where the identity is known. */
fun interface SubtitleDevice {
    fun credentials(): Pair<String, String>
}

/**
 * A subtitle file, asked of the portal by its OpenSubtitles id (owner, 2026-12-02).
 *
 * ```
 *   POST {portal}/api/v1/device/subtitle  {macAddress, deviceKey, fileId}
 *     200  the file, as text            ──► cues
 *     4xx/5xx  {"error": "<reason>"}    ──► a reason the sheet says in a sentence
 * ```
 *
 * ## Why the portal and not OpenSubtitles
 *
 * OpenSubtitles counts downloads per account, and the app had one account built into it: five a day for every viewer
 * together, and a password anyone could take out of the APK. The portal holds the account, fetches a file from
 * OpenSubtitles the first time any device asks for it, keeps it, and hands it to every device after that without asking
 * OpenSubtitles again. So the allowance is spent on files, not on viewers. It answers only a device that proves itself with
 * its address and key, as every other device route does, and lets one device cause at most a few dozen fetches a day.
 *
 * The file is parsed as it arrives, as it was when it came from OpenSubtitles: it never touches the disk.
 *
 * @param endpoint the route's address: `PortalConfig.api("device/subtitle")`.
 * @param device the device's address and key, read when a file is asked for.
 */
class PortalSubtitleFiles(
    private val client: OkHttpClient,
    private val endpoint: () -> String,
    private val device: () -> Pair<String, String>,
) {

    /**
     * The step the portal last refused, as one line -- `portal · 429 · too_many` -- or null after one that worked. For a
     * development build to show under the sentence a viewer reads; see the player's subtitle sheet.
     */
    @Volatile
    var lastRefusal: String? = null
        private set

    /** The file [fileId] names, parsed, or why not. Off the main thread; no exception escapes. */
    suspend fun fetch(fileId: Long): SubtitleResult<SubtitleTrack> = withContext(Dispatchers.IO) {
        lastRefusal = null
        runCatching { ask(fileId) }.getOrElse { error ->
            Log.w(TAG, "subtitle file from the portal failed", error)
            lastRefusal = "portal · ${error.javaClass.simpleName}" + (error.message?.let { ": ${it.take(80)}" } ?: "")
            SubtitleResult.Refused(SubtitleFailure.NETWORK)
        }
    }

    private fun ask(fileId: Long): SubtitleResult<SubtitleTrack> {
        val (mac, key) = device()
        val body = JSONObject()
            .put("macAddress", mac)
            .put("deviceKey", key)
            .put("fileId", fileId)
            .toString()
            .toRequestBody(JSON)
        val request = Request.Builder()
            .url(endpoint())
            .header("Accept", "text/plain, application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val status = response.code
            if (!response.isSuccessful) {
                val reason = runCatching { JSONObject(response.body?.string().orEmpty()).optString("error") }.getOrNull().orEmpty()
                lastRefusal = "portal · $status" + (if (reason.isNotBlank()) " · $reason" else "")
                Log.w(TAG, "subtitle file refused: fileId=$fileId status=$status reason=$reason")
                return SubtitleResult.Refused(failureOf(status, reason))
            }
            val text = response.body ?: return SubtitleResult.Refused(SubtitleFailure.UNREADABLE)
            val track = text.charStream().buffered().use(SrtParser::parse)
            if (track.cues.isEmpty()) {
                lastRefusal = "portal · $status · no cues"
                return SubtitleResult.Refused(SubtitleFailure.UNREADABLE)
            }
            Log.i(TAG, "subtitle file: fileId=$fileId cues=${track.cues.size} kept=${response.header("X-Castivio-Kept")}")
            return SubtitleResult.Found(track)
        }
    }

    companion object {
        private const val TAG = "CastivioSubtitles"
        private val JSON = "application/json".toMediaType()

        /**
         * What the portal's answer means to a viewer. The reason it names first, as the status alone cannot tell a spent
         * account from a portal not set up: both are a 503.
         */
        internal fun failureOf(status: Int, reason: String): SubtitleFailure = when (reason) {
            "not_configured" -> SubtitleFailure.NOT_CONFIGURED
            "out_of_downloads" -> SubtitleFailure.OUT_OF_DOWNLOADS
            "too_many", "busy" -> SubtitleFailure.RATE_LIMITED
            "invalid_file", "too_large" -> SubtitleFailure.UNREADABLE
            "refused", "device_not_verified", "invalid_mac", "key_required" -> SubtitleFailure.REFUSED
            "too_many_attempts" -> SubtitleFailure.RATE_LIMITED
            else -> when (status) {
                401, 403 -> SubtitleFailure.REFUSED
                429 -> SubtitleFailure.RATE_LIMITED
                else -> SubtitleFailure.NETWORK
            }
        }
    }
}
