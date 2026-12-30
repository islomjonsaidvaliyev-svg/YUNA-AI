package com.yuna.ai

import java.net.URI

/**
 * Rejects insecure or malformed API endpoints before an API key is attached.
 * Custom provider URLs are supported, but credentials must never be embedded in the URL.
 */
internal fun isSafeHttpsEndpoint(value: String): Boolean {
    if (value.isBlank() || value.length > 2048 || value != value.trim()) return false
    return runCatching {
        val uri = URI(value)
        uri.isAbsolute &&
            uri.scheme.equals("https", ignoreCase = true) &&
            !uri.isOpaque &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null &&
            uri.rawFragment == null &&
            (uri.port == -1 || uri.port in 1..65535)
    }.getOrDefault(false)
}
