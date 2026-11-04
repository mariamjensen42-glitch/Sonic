plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.compose)
    // Screen 是 Navigation 3 的 @Serializable NavKey，路由参数靠生成的 serializer 编解码。
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cycling.core.navigation"
}

dependencies {
    // Screen / Navigator / AppleBottomNavigationBar 都直接用视觉基座里的类型。
    api(project(":core:designsystem"))

    api(libs.androidx.navigation3.runtime)
    api(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
}
