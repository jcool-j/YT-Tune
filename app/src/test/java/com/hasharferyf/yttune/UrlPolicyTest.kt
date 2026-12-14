package com.hasharferyf.yttune

import org.junit.Assert.*
import org.junit.Test

class UrlPolicyTest {
    @Test fun origins() {
        assertTrue(UrlPolicy.page("https://m.youtube.com/watch?v=123"))
        assertTrue(UrlPolicy.page("https://accounts.google.com:443/"))
        assertFalse(UrlPolicy.media("https://accounts.google.com/"))
        assertTrue(UrlPolicy.media("https://video.googlevideo.com/file"))
        assertFalse(UrlPolicy.page("https://video.googlevideo.com/file"))
        for (url in listOf("http://youtube.com", "https://youtube.com.evil.test", "file:///abc",
            "https://test@youtube.com", "https://youtube.com:80", "intent://youtube.com", "data:,a",
            "https://evilgooglevideo.com", "https://youtube.com%40evil.com", "blob:https://m.youtube.com/a")) {
            assertFalse(url, UrlPolicy.page(url))
            assertFalse(url, UrlPolicy.media(url))
        }
    }

    @Test fun names() {
        assertEquals("שיר.mp3", UrlPolicy.filename("../../שיר.mp3"))
        assertEquals("YT-Tune-download", UrlPolicy.filename(".."))
        assertTrue(UrlPolicy.filename("x".repeat(300)).length <= 90)
    }
}
