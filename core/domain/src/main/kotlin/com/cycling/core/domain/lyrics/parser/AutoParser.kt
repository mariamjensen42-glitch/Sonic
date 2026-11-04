package com.cycling.core.domain.lyrics.parser

import com.cycling.core.model.lyrics.SyncedLyrics
import com.cycling.core.model.lyrics.util.LyricsFormatGuesser

class AutoParser(private val guesser: LyricsFormatGuesser) : ILyricsParser {
    private val parsers = mutableMapOf<String, ILyricsParser>()

    init {
        registerParser("LRC", LrcParser)
        registerParser("ENHANCED_LRC", EnhancedLrcParser)
        registerParser("TTML", TTMLParser)
        registerParser("LYRICIFY_SYLLABLE", LyricifySyllableParser)
        registerParser("WORD_BY_WORD_LRC", WordByWordLrcParser)
        registerParser("YRC", YrcParser)
    }

    private fun registerParser(formatName: String, parser: ILyricsParser) {
        parsers[formatName] = parser
    }

    override fun parse(content: String): SyncedLyrics {
        val format = guesser.guessFormat(content)
        val parser = format?.name?.let { parsers[it] }

        return parser?.parse(content.split("\n"))
            ?: SyncedLyrics(lines = emptyList())
    }
}
