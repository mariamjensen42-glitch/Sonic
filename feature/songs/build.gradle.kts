plugins {
    alias(libs.plugins.sonic.android.feature)
}

android {
    namespace = "com.cycling.feature.songs"
}

dependencies {
    // 歌曲列表要用 PlayerViewModel / PlayerIntent 触发播放。
    implementation(project(":feature:player"))
}

kotlin {
    compilerOptions {
        // designsystem 的 apple/ 把 Compose `Style` 暴露成公开参数，按 opt-in 传播规则调用方也要开。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}
