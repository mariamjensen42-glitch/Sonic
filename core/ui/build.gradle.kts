plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.compose)
    alias(libs.plugins.sonic.android.hilt)
}

android {
    namespace = "com.cycling.core.ui"
}

kotlin {
    compilerOptions {
        // 这里直接用 designsystem 的 `styleable` / `Style`，与 :core:designsystem 一样整体 opt-in，
        // 免得每个文件都写 @file:OptIn(ExperimentalFoundationStyleApi::class)。
        optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}

dependencies {
    // 主题、图标、Liquid Glass 组件都在 designsystem，这里只做业务级的共享组合组件。
    api(project(":core:designsystem"))
    api(project(":core:model"))
    implementation(project(":core:domain"))

    // DownloadRequestProvider 是个 @HiltViewModel，这里要用 hilt-navigation-compose 取它。
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // 页面级液态玻璃：详情页自己录一层 backdrop，顶栏圆钮在记录之外采样它
    // （玻璃控件不能画在被录制图层里，否则会把自身拍进去形成递归）。
    implementation(libs.backdrop)

    testImplementation(libs.mockk)
}
