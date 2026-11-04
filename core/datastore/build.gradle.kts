plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
}

android {
    namespace = "com.cycling.core.datastore"
}

dependencies {
    api(project(":core:model"))
    // AiInfoCacheStore 直接把缓存落到 Room，所以这里必须看得见 DAO / Entity。
    implementation(project(":core:database"))

    api(libs.androidx.datastore.preferences)

    // PlaybackStateStore 把播放队列存成 JSON 串。
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.timber)
}
