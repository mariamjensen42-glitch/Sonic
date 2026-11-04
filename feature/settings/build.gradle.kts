plugins {
    alias(libs.plugins.sonic.android.feature)
}

android {
    namespace = "com.cycling.feature.settings"
}

dependencies {
    // 设置页是聚合页：把下面几张子页的 Content 嵌进来，方向单向（它们不认识 settings）。
    implementation(project(":feature:account"))
    implementation(project(":feature:equalizer"))
    implementation(project(":feature:onlinesources"))
}

kotlin {
    compilerOptions {
        // designsystem 的 apple/ 把 Compose `Style` 暴露成公开参数，按 opt-in 传播规则调用方也要开。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}
