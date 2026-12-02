package com.castivio.data.subtitles

/**
 * The OpenSubtitles key the subtitle search needs, and whether it is there.
 *
 * ## Not read from `BuildConfig` here
 *
 * This is a plain value type, constructed by the DI module from `BuildConfig` and by tests
 * from literals. That is the whole reason it exists: `BuildConfig` is generated per module
 * and per build type, so a class that read it directly could not be exercised in a test
 * without the build having credentials in it — which is exactly the situation this design
 * exists to avoid.
 *
 * ## Missing is a state, not an error
 *
 * A clone with no key builds, runs and passes its tests, so [configured] is a question every
 * caller has to be able to ask. The alternative — throwing on construction — would mean the
 * player's Hilt graph failed to build on a developer's machine because they had no
 * OpenSubtitles account, taking down playback to protect a search.
 *
 * ## The key alone
 *
 * It held an account's username and password as well, because OpenSubtitles issues a download
 * only to a logged-in account. The download is the portal's now -- see [PortalSubtitleFiles] --
 * and the account is in the portal's secrets, not in an app anyone can take apart (owner,
 * 2026-12-02).
 */
data class OpenSubtitlesCredentials(
    val apiKey: String,
) {
    val configured: Boolean
        get() = apiKey.isNotBlank()

    companion object {
        /** What an unconfigured clone has. Named, so a test can say what it is testing. */
        val NONE = OpenSubtitlesCredentials(apiKey = "")
    }
}
