package com.cycling.data.player.audio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 播放器创建那一刻要读到的音频输出偏好。
 *
 * 为什么不让 `provideExoPlayer` 直接去问 `SettingsRepository`：那是一个 `Flow`，读第一个值要
 * 走 DataStore 的磁盘 IO，而 ExoPlayer 是在主线程上被 Hilt 建出来的 —— 在提供者里 `runBlocking`
 * 一个 DataStore 首读等于把冷启动挂在一张磁盘读上。
 *
 * 所以这里做成「Application 在后台线程先灌一次值，播放器创建时同步取」：
 * - [seed] 由 `SonicApplication` 启动协程调用，顺带把 DataStore 读完；
 * - [awaitSeeded] 只在播放器创建时调一次，等不到就按默认值（关闭）继续 ——
 *   浮点输出是可选增强，慢一拍最多是多播一遍 16 位，不会卡住启动。
 */
@Singleton
class AudioOutputConfig @Inject constructor() {

    private val seeded = CompletableDeferred<Unit>()

    @Volatile
    private var floatOutput: Boolean = false

    /** 32 位浮点输出当前是否打开。 */
    val floatOutputEnabled: Boolean
        get() = floatOutput

    /** 首次灌值；之后 DataStore 每次变更也走这里，保证设置页改完下次启动即生效。 */
    fun seed(enabled: Boolean) {
        floatOutput = enabled
        if (!seeded.isCompleted) seeded.complete(Unit)
    }

    /**
     * 等到首次灌值完成（最多 [timeoutMs]）。
     *
     * 返回后 [floatOutputEnabled] 就是磁盘上那个值；超时说明 DataStore 首读异常慢，
     * 这时按默认值建播放器比让用户盯着空白界面更合理。
     */
    fun awaitSeeded(timeoutMs: Long = SEED_TIMEOUT_MS) {
        if (seeded.isCompleted) return
        runBlocking { withTimeoutOrNull(timeoutMs) { seeded.await() } }
    }

    private companion object {
        /** DataStore 首读在真机上通常 5~20ms；给到 250ms 已经是很宽松的上限。 */
        const val SEED_TIMEOUT_MS = 250L
    }
}
