plugins {
    alias(libs.plugins.sonic.android.feature)
}

android {
    namespace = "com.cycling.feature.widget"
}

dependencies {
    // 桌面小组件：Glance 是独立于 Compose UI 的远端 UI 描述，只能复用主题色。
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
}

kotlin {
    compilerOptions {
        // designsystem 的 apple/ 把 Compose `Style` 暴露成公开参数，按 opt-in 传播规则调用方也要开。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}
