plugins {
    // 迁移到约定插件：SDK / Java 版本由 sonic.android.library 统一。
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cycling.data"
}

dependencies {
    // 仓库实现在这里，它把下面这些 core 模块串起来，所以全部用 api 往上暴露。
    api(project(":core:model"))
    api(project(":core:domain"))
    api(project(":core:database"))
    api(project(":core:datastore"))
    api(project(":core:network"))
    api(project(":core:online"))
    api(project(":core:player"))
    api(project(":core:lyrics"))

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.network.okhttp)
    implementation(libs.timber)

    testImplementation(libs.mockk)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
