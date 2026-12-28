package com.example.textanimation.net

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** HTTPS anywhere; plain HTTP only to this device (and, in debug builds, the emulator's host). */
fun isAllowedBaseUrl(url: String, debug: Boolean): Boolean {
    val parsed = url.trim().toHttpUrlOrNull() ?: return false
    if (parsed.isHttps) return true
    return parsed.host == "localhost" || parsed.host == "127.0.0.1" || (debug && parsed.host == "10.0.2.2")
}
