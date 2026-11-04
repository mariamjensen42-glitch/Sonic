plugins {
    // 纯 Kotlin/JVM。核心层（仓库接口 + 用例 + 歌词解析 + 刮削匹配）不碰 Android API，
    // 因此不申请 android.library —— 单测直接跑 JVM，比 Robolectric/仪器测试快得多。
    alias(libs.plugins.sonic.jvm.library)
}

dependencies {
    api(project(":core:model"))

    // 用例与仓库接口之间只靠 Flow 协作。
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.mockk)
    // SongFixture 等测试替身由 :core:model 的 testFixtures 提供（同一份数据，不复制）。
    testImplementation(testFixtures(project(":core:model")))
}
