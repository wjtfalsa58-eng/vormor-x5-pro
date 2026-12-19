# VORMOR-X5-pro 点读笔 · 本地 AI 改造

把一支 **VORMOR-X5-pro** 点读笔（联发科 MT6580 / ARMv7 / Android 8.1 / 约 1 GB 内存 / 1.5 GB 内部存储 + SD 卡）改造成一台**完全离线**的本地 AI 助手：在笔上跑 llama.cpp 大模型对话、whisper.cpp 语音识别、SmolVLM 看图，再用几个自研 Android 程序和系统脚本把交互、内存、启动器串起来。

本仓库是这套改造中**自己写的部分**：三个 Android 应用 + 系统脚本 + 实测文档。模型、第三方引擎（llama.cpp / whisper.cpp）和固件备份不在这里。

## 仓库内容

| 路径 | 内容 |
|---|---|
| [`apps/qwenpen/`](apps/qwenpen/) | **Qwen 助手**（`com.qwenpen`）— 本地 AI 对话主程序：流式文字、语音输入、看图、模型切换、分享/剪贴板输入 |
| [`apps/memclear/`](apps/memclear/) | **内存清理**（`com.qwenpen.memclear`）— 跑大模型前一键释放内存 |
| [`apps/gate/`](apps/gate/) | **系统选择**（`com.qwenpen.gate`）— 开机 PIN 门 + 在「点读笔系统 / AI 系统」之间切换，带 Magisk root 授权与守护脚本 |
| [`scripts/backup/`](scripts/backup/) | 设备备份脚本：MTP 只读备份、断点续传备份、MTK BROM preloader 轮询、分区备份 |
| [`scripts/experiments/`](scripts/experiments/) | 改造过程中用的验证脚本（SD 卡挂载、写入测试、llama-cli 调试等），保留作参考 |
| [`scripts/build-apk.ps1`](scripts/build-apk.ps1) | 不用 Gradle、直接调用 Android build-tools 的 APK 构建脚本 |
| [`docs/pen-ai-features.txt`](docs/pen-ai-features.txt) | 笔上本地 AI 系统完整说明：模型实测速度、640 MB 内存生死线、硬件边界 |
| [`docs/sd-card-video-guide.txt`](docs/sd-card-video-guide.txt) | 用 SD 卡看视频的完整操作与格式说明 |
| [`docs/BUILDING.md`](docs/BUILDING.md) | 应用与推理引擎的构建步骤 |

## 设备与系统

- 型号：VORMOR-X5-pro，MT6580（4 核 Cortex-A7，无 AI 加速单元），Android 8.1（API 27）
- 内存约 964 MB；内部存储约 1.5 GB；SD 卡可到 500 GB
- 机器已 root（Magisk）；`apps/gate` 用 Magisk 策略给自身 UID 授权 root，以便切换系统与拉起原厂启动器
- SD 卡是 `noexec` 且不支持 mmap，模型只能用 `-lm none` 整体读入内存

> ⚠️ **路径写死了 SD 卡 UUID**：多个源码和脚本里是 `/storage/0AF4-908D/`（这是原机器的卡）。你的卡 UUID 不同就改 `apps/qwenpen/java/com/qwenpen/MainActivity.java` 的 `SD` 常量，以及对应脚本里的路径；或者做一个同名软链接。

## 快速开始

前置：点读笔已 root 并开启 ADB；电脑有 `adb`。

1. **装三个 APK**（也可以到 [Releases](../../releases) 直接下载）
   ```bash
   adb install QwenPen.apk
   adb install MemClear.apk
   adb install Gate.apk
   ```
2. **放语音引擎**（whisper.cpp 的 `whisper-cli`，从 `docs/BUILDING.md` 自己编译或取上游二进制）
   ```bash
   adb push whisper-cli /data/local/tmp/whisper-cli
   adb shell chmod 755 /data/local/tmp/whisper-cli
   ```
   `QwenPen.apk` 的 assets 里已经带了 `llama-cli` 与 `llama-mtmd-cli`（armeabi-v7a），首次启动会解压到应用私有目录。
3. **放模型**：把 `.gguf` 文件放到 SD 卡根目录（Qwen 助手启动时会扫描 SD 卡、`/sdcard/`、`/data/local/tmp/` 下的 `*.gguf`）。语音模型放 `/data/local/tmp/ggml-base-q5_1.bin` 或 SD 卡根目录。
4. **打开「Qwen 助手」** 即可提问；语音、看图、换模型都在界面里。跑大模型前可先用「内存清理」腾内存。

模型实测与选型（0.8B Q4_K_M 约 1.2 token/s，640 MB 是抖动线）见 [`docs/pen-ai-features.txt`](docs/pen-ai-features.txt)。

### Gate（系统选择 / 开机密码）可选配置

`apps/gate/README.md` 有完整步骤，核心是四步：

```bash
# 1) 给 Gate 的 UID 授 root（默认 UID 10065，安装后请用 `adb shell dumpsys package com.qwenpen.gate | grep userId` 确认）
adb push apps/gate/scripts/auth.sh /data/local/tmp/auth.sh
adb shell su -c 'sh /data/local/tmp/auth.sh'

# 2) 开机守护：把脚本放到 Magisk 的 service.d
adb push apps/gate/scripts/gate_watch.sh /data/local/tmp/gate_watch.sh
adb shell su -c 'cp /data/local/tmp/gate_watch.sh /data/adb/service.d/ && chmod 755 /data/adb/service.d/gate_watch.sh'

# 3) 重启后 Gate 会成为桌面 Launcher；首次进入管理设置后请立即改掉默认密码
```

源码里的默认密码是占位值（`111111` / `222222` / `0000`），**务必在管理设置里修改**。Gate 只是本机界面锁，不提供真正的安全隔离；root 是本项目的硬前提。

## 构建自己的 APK

见 [`docs/BUILDING.md`](docs/BUILDING.md)。最短路径（Windows，需 JDK 17 + Android build-tools + 一个 platform 的 `android.jar`）：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 `
  -JdkHome D:\apk-build\jdk-17.0.12+7 `
  -BuildTools D:\apk-build\android-14 `
  -AndroidJar D:\apk-build\android-13\android.jar `
  -App all
```

QwenPen 需要 `apps/qwenpen/assets/llama-cli` 与 `llama-mtmd-cli`（默认被 `.gitignore` 忽略，见 `docs/BUILDING.md` 的引擎编译章节）。其余两个应用可直接构建。

## 不包含的内容

- **固件/分区备份**、设备序列号与完整分区表（留在原机器，不上传）
- **GGUF 模型文件**（体积大，且各模型有各自的许可证）
- **llama.cpp / whisper.cpp 源码**（第三方项目，按其上游许可证使用；本仓库只说明构建参数）
- 个人向的 Ren'Py 视觉小说及其素材（属于另一个独立项目，且含个人内容与第三方音频/字体，不在此发布）

## 许可

本仓库中**自研代码与文档**以 MIT 许可发布，见 [`LICENSE`](LICENSE)。

依赖的第三方组件：llama.cpp、whisper.cpp（MIT）、Android SDK/NDK 构建工具、各 GGUF 模型（遵循各自许可证）。本项目与 VORMOR、腾讯微信、DeepSeek Harness 官方均无隶属关系。

## 免责声明

给点读笔 root、刷分区、改启动器都有**变砖 / 丢数据**的风险，请只在自己拥有的设备上、并先完整备份后再操作。本仓库按「现状」提供，不对设备损坏或数据丢失负责。
