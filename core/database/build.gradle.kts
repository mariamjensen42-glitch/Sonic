plugins {
    alias(libs.plugins.sonic.android.library)
    // Room 的 KSP 处理器 + schemaLocation 都由约定插件统一配（指到本模块的 schemas/）。
    alias(libs.plugins.sonic.android.room)
    alias(libs.plugins.sonic.android.hilt)
}

android {
    namespace = "com.cycling.core.database"
}

dependencies {
    // DAO 的返回类型、Entity 的转换都直接用领域模型，所以 model/domain 都用 api 往外暴露。
    api(project(":core:model"))
    api(project(":core:domain"))

    // 标签读写（AudioMetadataHelper）：MP3/FLAC/OGG/MP4/WAV/AIFF/WMA/DSF。
    implementation(libs.jaudiotagger)

    implementation(libs.timber)
}
