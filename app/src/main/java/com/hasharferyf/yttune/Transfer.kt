package com.hasharferyf.yttune

import java.util.Base64

internal data class Transfer(val id: String, val size: Long, val mime: String, val name: String) {
    companion object {
        const val CHUNK = 49152
        val extensions = mapOf("video/mp4" to "mp4", "audio/mp4" to "m4a",
            "audio/mpeg" to "mp3", "audio/webm" to "webm", "video/webm" to "webm")
        fun parse(message: String): Transfer? {
            if (message.length !in 1..256) return null
            val fields = message.split('|')
            if (fields.size != 5 || fields[0] != "begin" || !fields[1].matches(Regex("[0-9a-f]{32}"))) return null
            val size = fields[2].toLongOrNull() ?: return null
            if (size !in 1L..2147483648L || fields[4].length !in 1..112) return null
            val extension = extensions[fields[3]] ?: return null
            val stem = UrlPolicy.filename(fields[4].substringBeforeLast('.')).trim(' ', '.').take(72)
            return Transfer(fields[1], size, fields[3], stem.ifBlank { "YT-Tune" } + "." + extension)
        }
    }

    fun decode(encoded: String, offset: Long): ByteArray {
        require(offset in 0 until size && encoded.length in 1..65536)
        val bytes = Base64.getDecoder().decode(encoded)
        require(bytes.size.toLong() == minOf(CHUNK.toLong(), size - offset))
        return bytes
    }
}
