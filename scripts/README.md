# 脚本说明

> 所有路径都是原机环境，换设备/换电脑后请先改路径。所有涉及分区的操作都要先备份、确认设备型号；写错分区会变砖。

## backup/

- `backup-mtp.ps1` — 通过 Windows Shell/MTP 把设备内部存储与 SD 卡**只读**递归备份到 `DestRoot\<时间戳>`，单个文件拷贝后校验大小稳定，失败的列进 `_failed.txt`。参数：`-DeviceName`（默认 `VORMOR-X5-pro`）、`-DestRoot`、`-MaxDepth`。
- `backup-resume.ps1` — 对指定目录做断点续传：已存在的文件跳过，只补没拷完的文件夹；先列出 `内部共享存储空间` 与 `SD卡` 下的常见目录，再逐个拷贝。
- `preloader-sweep.ps1` — MTK BROM 模式下轮询 PNP 设备（VID_0E8D/PID_0003 或 2000），用 `mtkclient` 的 `mtk.py printgpt --preloader <候选>` 逐个尝试 6580 的 preloader，成功即停并把输出存到 `success_output.txt`。需要 `D:\mtk-tools\venv` 与 `mtkclient-main`，按实际路径改。
- `backup_all.sh` — **在笔上用 root 执行**：遍历 `/dev/block/.../by-name` 的 27 个分区，逐个 `dd` 到 SD 卡的 `pen-backup/` 并写 MD5 到 `backup.log`。约 7.29 GB，确保 SD 卡空间足够。
- `list_parts.sh` — 列出 by-name 分区、字节数、MB 数与合计。

## experiments/

改造过程中的验证脚本，**不建议直接照抄执行**，保留用于复现与参考：

- `bt_*.sh` — 把 B 站客户端（`com.chinasoul.bt`）的离线视频缓存绑定挂载到 SD 卡的各种尝试（`mount --bind`、vold 设备、按 UID 写测试）。
- `captest*.sh` — 对 SD 卡（`/mnt/media_rw/9016-4EF8/_captest`）连续写 256 MB 文件并比对 MD5，测写入容量与掉速/坏块。
- `run4.sh` / `help.sh` — 在笔上用 `adb shell` 直接调 `llama-cli` 的参数调优与能力探查（`-lm none`、`-st`、`-t 4` 等）。

## build-apk.ps1

构建三个自研 APK，说明见仓库根的 [`docs/BUILDING.md`](../docs/BUILDING.md)。
