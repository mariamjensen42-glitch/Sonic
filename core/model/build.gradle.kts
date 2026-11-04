plugins {
    // 纯 Kotlin/JVM：core:model 里不允许出现 android.* / androidx.*，
    // 这是模块边界的硬约束（domain 层当前也是零 Android 依赖，所以能整体下沉）。
    alias(libs.plugins.sonic.jvm.library)

    // 给 :core:domain 的测试提供 SongFixture 这类测试替身，不靠复制源码。
    `java-test-fixtures`
}

dependencies {
    // 领域模型本身不需要协程；convention 里的 coroutines 是给 JVM 核心模块的默认配置。
    // 序列化暂未使用（模型里没有 @Serializable），需要时再加 kotlinx-serialization-core。
}
