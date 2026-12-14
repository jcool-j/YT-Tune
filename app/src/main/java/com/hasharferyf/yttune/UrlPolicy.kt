package com.hasharferyf.yttune

import java.net.URI

internal object UrlPolicy {
    private val youtube = setOf("youtube.com", "m.youtube.com", "www.youtube.com", "music.youtube.com")
    private val signIn = setOf("accounts.google.com", "consent.google.com")
    private fun host(raw: String): String? = runCatching {
        val uri = URI(raw)
        val name = uri.host?.lowercase() ?: return null
        if (uri.scheme != "https" || uri.rawUserInfo != null ||
            uri.rawAuthority.lowercase() !in setOf(name, "$name:443")) return null
        name
    }.getOrNull()

    fun page(raw: String) = host(raw)?.let { it in youtube || it in signIn } == true

    fun media(raw: String) = host(raw)?.let {
        it in youtube || it.endsWith(".googlevideo.com")
    } == true

    fun filename(raw: String) = raw.substringAfterLast('/').substringAfterLast(92.toChar())
        .replace(Regex("[^a-zA-Z0-9א-ת._ -]"), "_").trim(' ', '.').takeLast(90)
        .ifBlank { "YT-Tune-download" }
}
