# Heart 1.4

给阉割了系统导航栏的 **Android 11 墨水屏阅读器** 用的浮动导航。**1.4 定版。**

机器回不了桌面、打不开抽屉时，用 **adb 安装并启动**。点开爱心三键：

- 返回 `‹`  → `KEYCODE_BACK`
- 主页 `□`  → `KEYCODE_HOME`
- 清后台 `×`  → 杀掉除默认桌面和 Heart 外的全部应用（含当前阅读器），回桌面；系统 `Toast`「已关闭后台应用 n 个」

单击展开，点键或点屏幕其他位置收回。拖动可挪位置。无动画。爱心是透明底实心，不带白方块。

包名：`io.github.kekeqwq.heart`  
版本：**1.4**（versionCode 14）  
日期：2026-08-27  
许可：GNU GPL v3 或更新版本

## 依赖

- 已 root 的 Android 11（Magisk 或 KernelSU）
- USB 调试已开，`adb devices` 能看到该机
- 第一次运行必须在 Magisk / KSU 里 **永久允许 Heart**
- 构建：NixOS（`flake.nix`：`nixos-unstable-small` + nixpkgs `androidenv`）或 Linux + JDK 17

不走「显示在其他应用上层」，不走无障碍。悬浮窗由 uid 0 `app_process` 注入。

---

## 用 adb 安装并启动（没有导航键时）

```
包名           io.github.kekeqwq.heart
启动 Activity  io.github.kekeqwq.heart/.LaunchActivity
服务           io.github.kekeqwq.heart/.OverlayService
```

### 1. 连上设备

```bash
adb devices          # 应是 device，不能是 unauthorized
```

`unauthorized` 时在设备上点允许 USB 调试；点不到则：

```bash
adb kill-server && adb start-server && adb devices
```

### 2. 安装

```bash
adb install -r build/Heart.apk
```

签名冲突先卸再装：

```bash
adb uninstall io.github.kekeqwq.heart
adb install build/Heart.apk
```

`pm` 卡住时走 root：

```bash
adb push build/Heart.apk /data/local/tmp/Heart.apk
adb shell su -c 'pm install -r /data/local/tmp/Heart.apk'
```

### 3. 启动

```bash
adb shell am start -n io.github.kekeqwq.heart/.LaunchActivity
```

若提示必须从前台启动：

```bash
adb shell su -c 'am start -n io.github.kekeqwq.heart/.LaunchActivity'
```

弹出「关于 Heart」，同时注入爱心。点 **确定** 关掉关于页。挡住书、点不到时：

```bash
adb shell input keyevent 4   # 关关于页，爱心还在
```

### 4. 第一次允许 root

Magisk / KSU 必须 **允许并勾永久**。只此一次，之后开机由 `service.d` 拉起。

点不到授权框时（Magisk）：

```bash
adb shell su -c 'magisk --sqlite "UPDATE policies SET policy=2,until=0 WHERE uid=(SELECT uid FROM policies WHERE uid IN (SELECT uid FROM packages WHERE package_name='"'"'io.github.kekeqwq.heart'"'"'))"'
```

或打开 Magisk「超级用户」手动放行 Heart。KernelSU 点通知允许即可。

### 5. 只要爱心、不要关于页

```bash
adb shell su -c 'sh /data/local/tmp/heart-inject.sh'
```

### 6. 开机

第一次注入后写入 `/data/adb/service.d/99heart.sh`。之后开机十几秒爱心自己出现。

### 7. 日志

```bash
adb shell su -c 'tail -50 /data/local/tmp/heart.log'
```

`DAEMON_OK` / `running at` 表示悬浮窗已加上。清后台会有 `killBg N`。

### 8. 核对清后台是否生效

点 `×` 前后各跑一遍：

```bash
adb shell dumpsys window | grep mCurrentFocus
adb shell dumpsys activity recents | grep -oE 'A=[0-9]+:[a-zA-Z0-9._]+'
adb shell su -c 'grep killBg /data/local/tmp/heart.log | tail'
```

清完后 recents 里应只剩桌面和 Heart，前台是 HOME。

---

## 在 NixOS 上构建

`nixpkgs` 用 **`nixos-unstable-small`**，Android 套件用 nixpkgs **`androidenv`**（build-tools 34 + `android.jar` 34；清单 `targetSdk 30`）。不要自己下 SDK。只支持 **x86_64-linux**。

```bash
unzip heart-1.4-src.zip
cd heart-1.4
nix develop          # 第一次拉 SDK，较慢
make apk             # build/Heart.apk
```

装到设备：

```bash
adb install -r build/Heart.apk
adb shell su -c 'am start -n io.github.kekeqwq.heart/.LaunchActivity'
```

或：

```bash
nix build            # result/Heart.apk
adb install -r result/Heart.apk
adb shell su -c 'am start -n io.github.kekeqwq.heart/.LaunchActivity'
```

`Makefile` 读 `ANDROID_BUILD_TOOLS`、`ANDROID_JAR`（flake 已导出）。

## 不用 Nix

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export ANDROID_HOME=$ANDROID_SDK_ROOT
export ANDROID_BUILD_TOOLS=$ANDROID_SDK_ROOT/build-tools/34.0.0
export ANDROID_JAR=$ANDROID_SDK_ROOT/platforms/android-34/android.jar
make apk
adb install -r build/Heart.apk
adb shell su -c 'am start -n io.github.kekeqwq.heart/.LaunchActivity'
```

无 Gradle：`javac -g:none`、`d8 --release`、`aapt`、`zipalign`、`apksigner`。

## 使用

| 操作 | 行为 |
| --- | --- |
| `am start` / 点图标 | 注入爱心，弹出关于 |
| 点爱心 | 横向展开三键 |
| 点返回 / 主页 | `keyevent`，然后收回 |
| 点 × | 全杀（留桌面、Heart），回桌面，系统 Toast 报个数 |
| 点屏幕其他位置 | 收回 |
| 拖动 | 挪位置并记住 |
| `adb shell input keyevent 4` | 关掉关于页 |

## 源码结构

```
Makefile                 javac + d8 + aapt
flake.nix                nixos-unstable-small + androidenv
AndroidManifest.xml
src/io/github/kekeqwq/heart/
  LaunchActivity.java    注入 + 关于
  OverlayService.java    开机注入；系统 Toast
  Root.java              su、inject.sh、清后台
  RootDaemon.java        uid 0 addView
  NavView.java           爱心与三键
  Dark.java
  BootReceiver.java
res/drawable/ic_launcher.xml
99heart.sh
LICENSE / COPYING
```

## 许可

Copyright (C) 2026 kekeqwq

Heart is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free
Software Foundation, either version 3 of the License, or (at your
option) any later version.

完整文本见 [`LICENSE`](LICENSE)。

SPDX-License-Identifier: GPL-3.0-or-later
