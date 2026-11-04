plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.compose)
}

android {
    namespace = "com.cycling.core.designsystem"
}

kotlin {
    compilerOptions {
        // apple/ 下的组件把 `Style` 暴露成公开参数（`style: Style = Style`），而 Style / styleable
        // 都还带 ExperimentalFoundationStyleApi。按 opt-in 传播规则，拿到这个参数的调用方也要
        // opt-in —— 逐个文件写 @file:OptIn 只是噪声，模块整体开启。
        // :presentation 也开了同样的 opt-in（它直接消费这些组件）。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}

dependencies {
    api(project(":core:model"))

    // Liquid Glass（Kyant Backdrop）。用 api 是因为调用方要自己建 LayerBackdrop 并传给组件。
    api(libs.backdrop)

    // 封面取色（ArtColorExtractor）走 androidx.palette。
    implementation(libs.androidx.palette)
    implementation(libs.androidx.compose.foundation)

    // MediaCards / HiResBadge 用 coil3 的 AsyncImage；CoverArtworkLoader / Theme / WallpaperTint 打日志用 Timber。
    implementation(libs.coil.compose)
    implementation(libs.timber)
}
