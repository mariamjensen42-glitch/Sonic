plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
}

android {
    namespace = "com.cycling.core.lyrics"
}

dependencies {
    api(project(":core:model"))

    // 逐字歌词本机对齐：wav2vec2-CTC / fa-zh-CIF 模型走 ONNX Runtime 推理，音频不出设备。
    implementation(libs.onnxruntime.android)

    // MediaExtractor / MediaCodec 解 PCM 交给对齐引擎。
    implementation(libs.timber)
}
