plugins {
    alias(libs.plugins.sonic.android.feature)
}

android {
    namespace = "com.cycling.feature.ai"
}

dependencies {
    // AI 说明页的 Markdown 渲染。
    implementation(libs.compose.markdown)
}

kotlin {
    compilerOptions {
        // designsystem 的 apple/ 把 Compose `Style` 暴露成公开参数，按 opt-in 传播规则调用方也要开。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}
