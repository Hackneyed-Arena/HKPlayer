package com.hackneyed.hkplayer.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleMatcherTest {

    @Test
    fun exactBaseNameMatches() {
        assertTrue(SubtitleMatcher.matches("Movie.2026.1080p", "Movie.2026.1080p.srt"))
    }

    @Test
    fun languageSuffixMatches() {
        assertTrue(SubtitleMatcher.matches("Movie", "Movie.en.srt"))
        assertTrue(SubtitleMatcher.matches("Movie", "Movie_English.ass"))
        assertTrue(SubtitleMatcher.matches("Movie", "Movie-English.vtt"))
        assertTrue(SubtitleMatcher.matches("Movie", "Movie forced.srt"))
    }

    @Test
    fun differentVideoDoesNotMatch() {
        assertFalse(SubtitleMatcher.matches("Movie", "OtherMovie.srt"))
        assertFalse(SubtitleMatcher.matches("Movie", "Movie2.srt"))
    }

    @Test
    fun nonSubtitleFilesDoNotMatch() {
        assertFalse(SubtitleMatcher.matches("Movie", "Movie.mp4"))
        assertFalse(SubtitleMatcher.matches("Movie", "Movie.txt"))
    }

    @Test
    fun blankBaseNameNeverMatches() {
        assertFalse(SubtitleMatcher.matches("", "Movie.srt"))
    }

    @Test
    fun mimeTypeFollowsExtension() {
        assertTrue(SubtitleMatcher.mimeType("a.srt") == "application/x-subrip")
        assertTrue(SubtitleMatcher.mimeType("a.ass") == "text/x-ssa")
        assertTrue(SubtitleMatcher.mimeType("a.vtt") == "text/vtt")
    }
}
