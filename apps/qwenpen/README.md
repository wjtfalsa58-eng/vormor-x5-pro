# Qwen 助手（`com.qwenpen`）

点读笔上的本地 AI 对话主程序。零网络请求，模型和引擎都在笔上。

## 功能（对应 `MainActivity.java`）

- **文字问答**：点「发送」提问，输出流式逐字显示；分「思考中」与「回答」两段，状态栏显示已显示字数 / 用时。
- **语音输入**：点「语音」录音（最长 6 秒）→ `whisper-cli` 转文字 → 自动提问。要求 `/data/local/tmp/whisper-cli` 与 `ggml-base-q5_1.bin`（或 SD 卡上的同名模型）。
- **看图**：选中 SmolVLM 一类视觉模型后「看图」可用；从相册选图，调用 `llama-mtmd-cli` 与同名 `mmproj-*.gguf` 出英文描述。
- **模型切换**：启动时扫描 `SD/`、`/sdcard/`、`/data/local/tmp/` 下的 `*.gguf`，用下拉框切换。当前模型大于可用内存的一部分时会临时把模型复制到应用私有目录（应对 SD 卡 noexec / 不支持 mmap）。
- **分享 / 剪贴板输入**：注册为系统分享目标；复制文字后切回 App 会自动填入输入框。

## 源码结构

```
AndroidManifest.xml
java/com/qwenpen/MainActivity.java
res/layout/activity_main.xml
res/values/strings.xml
assets/                # 构建前放入 llama-cli 与 llama-mtmd-cli（默认 .gitignore）
```

`assets/` 下的两个可执行文件是 llama.cpp 的 Armv7 静态构建（约 7.9 MB / 40 MB），首次启动由 `extractBinary()` 解压到应用私有目录。构建见 [`../../docs/BUILDING.md`](../../docs/BUILDING.md)。

## 注意

- `SD` 常量写死为原机的 `/storage/0AF4-908D/`，换卡要改这里（`MainActivity.java` 第 58 行附近）。
- `whisper-cli` 需要手动推到 `/data/local/tmp/whisper-cli` 并 `chmod 755`。
- 引擎命令行参数（`-lm none`、`-st`、`-t 4` 等）内嵌在 App 里，可对照 `docs/pen-ai-features.txt` 调整。
