package com.auralis.app.data.download

/** HTTP responses that may succeed after network/server recovery. */
object DownloadRetryPolicy {
    fun isRetryableHttpStatus(statusCode: Int): Boolean =
        statusCode == 408 ||
            statusCode == 425 ||
            statusCode == 429 ||
            statusCode in 500..599
}
