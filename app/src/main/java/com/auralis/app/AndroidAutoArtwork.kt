package com.auralis.app

import android.net.Uri

/**
 * Artwork exposed to external media controllers must be fetchable outside this process.
 *
 * App-private artwork is shared only through this app's non-exported FileProvider with
 * an explicit temporary read grant. HTTPS artwork remains a public remote resource.
 * file:// and arbitrary content:// URIs are intentionally not exposed to Auto.
 */
internal object AndroidAutoArtwork {
    fun isShareable(uri: Uri, packageName: String): Boolean {
        return when (uri.scheme?.lowercase()) {
            "https" -> !uri.host.isNullOrBlank()
            "content" -> uri.authority == "$packageName.fileprovider"
            else -> false
        }
    }

    fun isAppPrivateContentUri(uri: Uri, packageName: String): Boolean =
        uri.scheme == "content" && uri.authority == "$packageName.fileprovider"
}
