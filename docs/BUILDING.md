# 构建说明

## 1. 自研 Android 应用

三个应用都是**不用 Gradle 的最小 Android 工程**：一个 `AndroidManifest.xml`、`java/`、少量 `res/`，由 [`scripts/build-apk.ps1`](../scripts/build-apk.ps1) 依次调用 `aapt2 → javac → d8 → zipalign → apksigner` 出 APK。

需要的工具（任意版本的新旧组合均可，原机实测用的是）：

- JDK 17（`D:\apk-build\jdk-17.0.12+7`，需要 `javac`、`keytool`）
- Android SDK build-tools（原机 `D:\apk-build\android-14`，含 `aapt2.exe`、`d8.bat`、`zipalign.exe`、`apksigner.bat`）
- 任意一个 platform 的 `android.jar`（原机 `D:\apk-build\android-13\android.jar`）

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 `
  -JdkHome   D:\apk-build\jdk-17.0.12+7 `
  -BuildTools D:\apk-build\android-14 `
  -AndroidJar D:\apk-build\android-13\android.jar `
  -App all -OutDir out
```

- `-App` 可选 `qwenpen` / `memclear` / `gate` / `all`。
- 首次构建会在仓库根生成调试签名 `debug.keystore`（别名 `androiddebugkey`，store/key 密码均为 `android`），已列入 `.gitignore`。
- 源码是 UTF-8，脚本已强制 `javac -encoding UTF-8`；在中文 Windows 上不指定会按 GBK 解析报错。
- `gate` 没有 `res/`，脚本会自动跳过 `aapt2 compile`。

**QwenPen 的引擎 assets**：`apps/qwenpen/assets/llama-cli` 与 `llama-mtmd-cli` 是第三方二进制，默认被 `.gitignore` 忽略。构建时用 `-AssetsDir <放这两个文件的目录>` 指定，或把它们放进 `apps/qwenpen/assets/`。缺失时脚本会警告，仍会生成一个缺引擎的 APK。

## 2. 推理引擎（第三方，不在本仓库）

### llama.cpp（Armv7 静态构建）

原机用 `llama.cpp-master`（CMake 缓存里 `GGML_BUILD_NUMBER=10000`，即 b10000 附近），NDK r27c，CMake 3.30.5，Ninja。关键 CMake 参数（取自实际构建缓存）：

```text
CMAKE_TOOLCHAIN_FILE = <ndk>/build/cmake/android.toolchain.cmake
ANDROID_ABI          = armeabi-v7a
ANDROID_PLATFORM     = android-27
CMAKE_BUILD_TYPE     = Release
GGML_OPENMP          = OFF
GGML_NATIVE          = OFF
GGML_LLAMAFILE       = OFF
GGML_CPU             = ON
GGML_RPC             = OFF
LLAMA_CURL           = OFF
LLAMA_BUILD_TESTS    = OFF
```

```bash
cmake -S llama.cpp -B build-armv7 -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=armeabi-v7a -DANDROID_PLATFORM=android-27 \
  -DCMAKE_BUILD_TYPE=Release \
  -DGGML_OPENMP=OFF -DGGML_NATIVE=OFF -DGGML_LLAMAFILE=OFF \
  -DLLAMA_CURL=OFF -DLLAMA_BUILD_TESTS=OFF
cmake --build build-armv7 --target llama-cli llama-mtmd-cli
llvm-strip --strip-unneeded build-armv7/bin/llama-cli build-armv7/bin/llama-mtmd-cli
```

把两个产物按 `llama-cli`、`llama-mtmd-cli` 的名字放进 QwenPen 的 `assets/`。裁剪后分别约 7.9 MB 与 40 MB。

### whisper.cpp（语音识别）

同一套 NDK/ABI/platform，额外参数：`GGML_OPENMP=OFF`、`GGML_NATIVE=OFF`、`GGML_LLAMAFILE=OFF`、`BUILD_SHARED_LIBS=OFF`、`WHISPER_BUILD_TESTS=OFF`。构建 `whisper-cli`，strip 后约 15 MB，推到笔上 `/data/local/tmp/whisper-cli`（`QwenPen` 会在需要时复制到自己的私有目录并执行）。

语音模型用 `ggml-base-q5_1.bin`（约 57 MB，中文优化在 App 侧做：强制中文、提示词引导、静音检测、幻觉过滤）。文件放 `/data/local/tmp/` 或 SD 卡根目录，二选一。

## 3. 模型（GGUF）

本仓库不附带模型。QwenPen 会从以下目录扫描 `*.gguf`：SD 卡根目录（源码里的 `SD` 常量，原机是 `/storage/0AF4-908D/`）、`/sdcard/`、`/data/local/tmp/`。

实测能跑的组合见 [`pen-ai-features.txt`](pen-ai-features.txt)：Qwen3.5-0.8B Q4_K_M（主力，约 1.2 token/s）、Qwen2.5-Coder-0.5B、Gemma3-270M、SmolVLM-256M（看图，需同名 `mmproj-*.gguf`）、Qwen2-Math-1.5B IQ2_M。每个模型的许可证由上游决定，请自行确认后再分发。
