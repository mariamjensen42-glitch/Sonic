package com.cycling.core.player.di

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.cycling.core.player.AndroidPlaybackServiceController
import com.cycling.core.player.PlaybackServiceController
import com.cycling.core.player.PlayerManager
import com.cycling.core.player.engine.ExoPlayerPlaybackEngine
import com.cycling.core.player.engine.PlaybackEngine
import com.cycling.core.domain.repository.PlayerRepository
import com.cycling.core.player.di.PlayerDispatcher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton
import com.cycling.core.player.audio.AudioOutputConfig
import com.cycling.core.player.audio.BeatAnalyzerProcessor
import com.cycling.core.player.audio.SoftwareEqualizerProcessor
import com.cycling.core.player.audio.SonicRenderersFactory

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayerModule {

    @Binds
    @Singleton
    abstract fun bindPlayerRepository(playerManager: PlayerManager): PlayerRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackEngine(engine: ExoPlayerPlaybackEngine): PlaybackEngine

    @Binds
    @Singleton
    abstract fun bindPlaybackServiceController(
        impl: AndroidPlaybackServiceController
    ): PlaybackServiceController

    companion object {

        @Provides
        @Singleton
        @OptIn(UnstableApi::class)
        fun provideExoPlayer(
            @ApplicationContext context: Context,
            equalizerProcessor: SoftwareEqualizerProcessor,
            beatAnalyzerProcessor: BeatAnalyzerProcessor,
            audioOutputConfig: AudioOutputConfig
        ): ExoPlayer {
            // The session id is generated and pinned up front rather than read back later:
            // `ExoPlayer.audioSessionId` stays AUDIO_SESSION_ID_UNSET until the first audio sink
            // exists.
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val sessionId = audioManager.generateAudioSessionId()

            // 浮点输出偏好只有建 sink 时读得到（ExoPlayer 没有运行时换 AudioSink 的入口），
            // 所以这里等 Application 灌好的那一份值；等不到按关闭处理，见 AudioOutputConfig。
            audioOutputConfig.awaitSeeded()

            val dataSourceFactory = DefaultDataSource.Factory(context)
            return ExoPlayer.Builder(context)
                .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
                .setHandleAudioBecomingNoisy(true)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .setRenderersFactory(
                    SonicRenderersFactory(
                        context = context,
                        audioProcessors = arrayOf(equalizerProcessor, beatAnalyzerProcessor),
                        floatOutput = { audioOutputConfig.floatOutputEnabled }
                    )
                )
                .build()
                .apply { setAudioSessionId(sessionId) }
        }

        /**
         * `Main.immediate` so engine calls made from the UI thread take effect synchronously
         * instead of hopping through the queue; tests substitute a test dispatcher.
         */
        @Provides
        @PlayerDispatcher
        fun providePlayerDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate
    }
}
