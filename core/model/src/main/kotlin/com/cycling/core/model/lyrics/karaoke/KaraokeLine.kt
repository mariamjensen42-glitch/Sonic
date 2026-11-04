package com.cycling.core.model.lyrics.karaoke

import com.cycling.core.model.lyrics.ISyncedLine
import com.cycling.core.model.lyrics.synced.SyncedLine

data class KaraokeLine(
    val syllables: List<KaraokeSyllable>,
    val translation: String?,
    val isAccompaniment: Boolean,
    val alignment: KaraokeAlignment,
    override val start: Int,
    override val end: Int,
    val phonetic: String? = null,
) : ISyncedLine {

    init {
        require(end >= start)
    }

    override val duration = end - start

    fun progress(current: Int): Float {
        return when {
            current < start -> 0f
            isFocused(current) -> (current - start).toFloat() / duration
            current > end -> 1f
            else -> 0f
        }.coerceIn(0f, 1f)
    }

    fun isFocused(current: Int): Boolean {
        if (!isAccompaniment)
            return current in start..end
        else
            return current in (start - 800)..(end + 800)
    }

}

