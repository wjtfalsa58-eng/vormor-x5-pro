# 内存清理（`com.qwenpen.memclear`）

点读笔只有约 964 MB 内存，大模型本身要吃 500 MB 以上；这个 16 KB 的小应用用于在跑模型前释放后台内存。

- 显示总内存 / 已用 / 可用 / 低内存阈值。
- 「一键清理内存」：先尝试系统隐藏的 `killBackgroundProcesses` 路径，再用逐个应用兜底。
- 「清理并打开 Qwen 助手」一步到位。
- 支持命令行触发：

```bash
adb shell am start -n com.qwenpen.memclear/.MainActivity --ez clean true
```

实测清理前可用 171 MB、清理后 751 MB（释放约 573 MB）。源码只有 `MainActivity.java` 与一个布局，构建见 [`../../docs/BUILDING.md`](../../docs/BUILDING.md)。
