package com.cycling.core.domain.lyrics.parser

import com.cycling.core.model.lyrics.SyncedLyrics

interface ILyricsParser {
    fun parse(lines: List<String>): SyncedLyrics {
        return parse(lines.joinToString("\n"))
    }

    fun parse(content: String): SyncedLyrics {
        return parse(content.split('\n'))
    }
}
