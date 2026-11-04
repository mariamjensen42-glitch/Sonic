package com.cycling.core.network.di

import com.cycling.core.network.lyrics.AmllLyricsProvider
import com.cycling.core.network.lyrics.KugouLyricsProvider
import com.cycling.core.network.lyrics.LrclibLyricsProvider
import com.cycling.core.network.lyrics.LxLyricsProvider
import com.cycling.core.network.lyrics.NetEaseLyricsProvider
import com.cycling.core.network.lyrics.QQMusicLyricsProvider
import com.cycling.core.domain.lyrics.provider.OnlineLyricsProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * The lyrics providers, bound as a set.
 *
 * Bound individually rather than as a map keyed by [com.cycling.core.model.LyricsProvider]
 * because the *set* is what the repository needs: it iterates the user's configured order and
 * looks each entry up. Adding a provider is then a new `@Binds` here plus one enum constant.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class LyricsModule {

    @Binds
    @IntoSet
    abstract fun bindAmllProvider(impl: AmllLyricsProvider): OnlineLyricsProvider

    @Binds
    @IntoSet
    abstract fun bindLrclibProvider(impl: LrclibLyricsProvider): OnlineLyricsProvider

    @Binds
    @IntoSet
    abstract fun bindNetEaseProvider(impl: NetEaseLyricsProvider): OnlineLyricsProvider

    @Binds
    @IntoSet
    abstract fun bindQqMusicProvider(impl: QQMusicLyricsProvider): OnlineLyricsProvider

    @Binds
    @IntoSet
    abstract fun bindKugouProvider(impl: KugouLyricsProvider): OnlineLyricsProvider

    @Binds
    @IntoSet
    abstract fun bindLxProvider(impl: LxLyricsProvider): OnlineLyricsProvider
}
