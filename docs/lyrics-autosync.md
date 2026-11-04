# 逐字歌词对齐（AutoSync）

把**只有行级时间**的歌词升级成逐字时间轴。整条链路在本机完成：音频解码 → ONNX 推理 →
CTC / CIF 对齐 → 结果缓存。不联网、不上传、不调用任何在线服务。

实现移植自 [MeloX-AutoSync](https://github.com/lladlam/MeloX-AutoSync)（MIT）的 Android 端，
模型导出契约、归一化规则、CTC Viterbi 与中文 CIF 后处理都与参考实现逐行对齐。

## 代码在哪

| 位置 | 职责 |
| --- | --- |
| `data/lyrics/autosync/AutoSyncAudioDecoder.kt` | MediaCodec 异步解码 + 63 抽头抗混叠重采样到 16 kHz 单声道，落成临时 PCM 文件 |
| `data/lyrics/autosync/OnnxCtcEngine.kt` | 英文 / 日文：`input_values` → `log_probs` / `logits`（图里烘了归一化） |
| `data/lyrics/autosync/ZhAlignmentEngine.kt` | 中文：`input_values` + `token_num` → `us_alphas` / `us_peaks` |
| `data/lyrics/autosync/CtcForcedAligner.kt` | CTC 强制对齐（Viterbi），含可行性/塌缩判定 |
| `data/lyrics/autosync/ZhCifPostprocess.kt` | 中文 `ts_prediction_lfr6_standard` 后处理 |
| `data/lyrics/autosync/AutoSyncText.kt` | 归一化、token 映射、按空格聚词、语言判定 |
| `data/lyrics/autosync/JaG2p.kt` | 日文假名 → 48 音素（**不含**汉字读音） |
| `data/lyrics/autosync/LyricsAlignmentEngine.kt` | 逐行窗口、语言路由、把结果拼成时间轴 |
| `data/repository/LyricsAlignmentRepositoryImpl.kt` | 缓存、失效规则、`KaraokeLine` 合并 |

入口在播放页 → 歌词页 → 右上角「选择歌词」面板的底部：**生成逐字歌词（本机模型）**。

## 装模型（手动，不入库）

模型必须放到 app 的外部私有目录，`adb push` 即可，不需要 root：

```
/sdcard/Android/data/com.cycling.sonic/files/autosync/<lang>/
```

`<lang>` 取 `en` / `zh` / `ja`，目录里必须同时有 `manifest.json` 和它 `files` 字段指名的 `.onnx`。
内部目录 `files/autosync/<lang>/` 也会被认，外部优先。

| 语言 | 模型 | 体积 |
| --- | --- | --- |
| en | `en-wav2vec2-base-960h-int8.onnx` + `en-vocab.json` | 117 MB |
| zh | `zh-fa-zh-int8.onnx` + `zh-tokens.json` + `zh-seg_dict` + `zh-am.mvn` | 54 MB |
| ja | `ja-hubert-phoneme-ctc-int8.onnx` + `ja-vocab.json` | 123 MB |

模型包从 MeloX-AutoSync 的 release 取（`android-models-v0.1.0-beta.4`），
索引 <https://github.com/lladlam/MeloX-AutoSync/releases/download/android-models-v0.1.0-beta.4/android-models.json>。

```bash
adb push en-wav2vec2-base-960h-int8.onnx \
  /sdcard/Android/data/com.cycling.sonic/files/autosync/en/
adb push manifest.json /sdcard/Android/data/com.cycling.sonic/files/autosync/en/
```

放好之后不用重启：下次进歌词页，面板底部会从「未安装模型」变成可点的入口。

## 跑一次会发生什么

1. 只解码**歌词覆盖的那一段**（第一行前 5 秒到末行后 15 秒），不是整轨。
2. 逐行取窗口（本行到下一行，两侧各 300 ms，最长 12 s）从 PCM 文件里读出来。
3. 按行判定语言：中文走 CIF，英文走 wav2vec2-CTC，日文走音素 CTC。同一时刻只驻留一个模型。
4. 结果写进 `files/autosync/timelines/<songId>.json`，下次起播直接读，不再推理。

真机参考耗时（MeloX 的回归数据，211 秒的 48 kHz MP3）：整首解码 ≈ 4.7 s，英文 47 行 322 词
推理 ≈ 45 s。本项目的进度条按已处理行数上报。

## 边界（刻意保留，不糊弄）

- **中文包会丢掉拉丁字母**：含英文单词的中文行整行拒绝，保留行级时间，不做近似。
- **日文只有假名路径**：汉字读音需要 OpenJTalk + NAIST 词典（MeloX 用 NDK 编了 `.so`，本项目
  没有打包）。汉字行被明确拒绝，不会用「模型加载成功」冒充「对齐成功」。
- **混排行（中日 + 英文）判为 Unknown**，两套包都会丢字，一律保留行级时间。
- **已经是逐字的歌词不会被覆盖**（用户手写、AMLL、逐字 LRC 优先级更高）。
- **在线曲目没有本地文件**，不可用。
- 单行对齐不可行（帧数不够、路径塌缩、span 非单调）时，这一行保持行级时间；**不会均分伪造**。
- 精度：模型是 INT8 量化版，与 FP32 的差异在 0.12~0.17 s（en/ja）与 0.02 s（zh）量级。
  官方状态是 `BETA / NOT_ACCEPTED_FOR_WORD_LEVEL_ACCURACY`，不要按「逐字精确」宣传。

## 体积

`onnxruntime-android` 会带进各 ABI 的 `libonnxruntime.so`（每 ABI 约 15–25 MB）。当前项目没有
`abiFilters`，四个 ABI 全进包；要瘦身就在 `app/build.gradle.kts` 里加
`ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }`（会同时影响 quickjs）。
