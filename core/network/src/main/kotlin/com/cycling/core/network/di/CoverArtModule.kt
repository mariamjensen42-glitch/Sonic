package com.cycling.core.network.di

import com.cycling.core.network.cover.ITunesCoverProvider
import com.cycling.core.network.cover.KugouCoverProvider
import com.cycling.core.network.cover.NetEaseCoverProvider
import com.cycling.core.network.cover.QQMusicCoverProvider
import com.cycling.core.domain.repository.CoverArtProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * The online cover sources, bound as a set.
 *
 * Bound as a set for the same reason as the lyrics providers: the repository owns the precedence
 * order and asks sources one at a time. Adding a source is a new `@Binds` here plus a
 * [com.cycling.core.model.CoverSource] constant.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CoverArtModule {

    @Binds
    @IntoSet
    abstract fun bindNetEaseCoverProvider(impl: NetEaseCoverProvider): CoverArtProvider

    @Binds
    @IntoSet
    abstract fun bindQqMusicCoverProvider(impl: QQMusicCoverProvider): CoverArtProvider

    @Binds
    @IntoSet
    abstract fun bindKugouCoverProvider(impl: KugouCoverProvider): CoverArtProvider

    @Binds
    @IntoSet
    abstract fun bindITunesCoverProvider(impl: ITunesCoverProvider): CoverArtProvider
}
