# 系统选择 / 界面锁（`com.qwenpen.gate`）

把点读笔的桌面换成自己的「PIN 门」，输入不同密码进入：

| 密码 | 去向 |
|---|---|
| `pin_pen`（默认 `111111`） | 原厂点读笔系统（`com.jxw.launcher/...ScanPenActivity`） |
| `pin_ai`（默认 `222222`） | AI 系统（Nexus Launcher 作为桌面，运行 Qwen 助手等） |
| `pin_admin`（默认 `0000`） | 修改三个密码的管理设置 |

> 默认密码是**占位值**，首次进入设置后请立刻修改。连续输错 3 次会锁定 60 秒。

## 组成

- `GateActivity`：PIN 键盘、密码校验、启动目标组件；作为 `HOME`/`LAUNCHER` Activity 注册，所以会被选为桌面。
- `GateService`：前台服务 + 亮屏广播，保证每次亮屏都回到密码页。
- `BootReceiver`：开机启动 `GateService`。
- `scripts/auth.sh`：给 UID `10065`（Gate 安装后的 UID）写入 Magisk 的 root 授权策略。
- `scripts/gate_watch.sh`：开机 20 秒后拉起服务并 `cmd package set-home-activity` 设为桌面，之后每 30 秒检查服务存活并自动补拉。

## 启用步骤

```bash
# 安装
adb install Gate.apk

# 查 Gate 的 UID（默认按 10065 写的，不同就给脚本里改掉）
adb shell dumpsys package com.qwenpen.gate | grep userId

# 授 root（Magisk 策略）
adb push apps/gate/scripts/auth.sh /data/local/tmp/auth.sh
adb shell su -c 'sh /data/local/tmp/auth.sh'

# 开机守护
adb push apps/gate/scripts/gate_watch.sh /data/local/tmp/gate_watch.sh
adb shell su -c 'cp /data/local/tmp/gate_watch.sh /data/adb/service.d/gate_watch.sh'
adb shell su -c 'chmod 755 /data/adb/service.d/gate_watch.sh'

# 立即生效（或重启）
adb shell su -c 'sh /data/adb/service.d/gate_watch.sh'
```

## 安全说明

- Gate 只是**本机界面遮挡**，不是安全边界；拥有 ADB/root 的人可以直接绕过。
- `auth.sh` 与 `GateService` 依赖 root（`su -c`）和 Magisk；没有 root 时 Gate 的「启动」会失败。
- 切换系统时 Gate 会 `am force-stop` 原厂启动器包（`com.jxw.launcher`），退出时会 `finish()` 自身。
