<div align="center">

# MiBand Pulse · 小米手环 9 Pro → OBS 局域网实时心率叠加

> **专为无蓝牙电脑主播打造的纯本地 / 局域网实时心率与摄像头边框 OBS 直播方案**
>
> Xiaomi Smart Band 9 Pro (BLE `0x180D`) · Android LAN & Bidirectional PC Relay (`:3030`) · 6 Transparent OBS Themes · Adaptive Cam Frame · Cloud Self-Update

[![Android Release](https://img.shields.io/github/v/release/LEFTX1/miband-obs-live?color=ff2e63&label=Android%20APK)](https://github.com/LEFTX1/miband-obs-live/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/LEFTX1/miband-obs-live/releases)
[![Zero AuthKey](https://img.shields.io/badge/BLE-Zero%20AuthKey-38bdf8)](#核心特性)

</div>

```text
小米手环 9 Pro (BLE 0x180D / 0x2A37) ──▶ 手机 MiBand Pulse ──▶ 同 Wi-Fi / 反向双向推流 ──▶ OBS 透明浏览器源
```

---

## 实机界面预览 · Visual Preview

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/preview-overlay.png" alt="MiBand Pulse OBS 实时心率叠加与 6 套皮肤工作台" width="100%" /><br />
      <sub><strong>💓 实时心率 OBS 叠加工作台 (<code>/</code>)</strong><br />三态立绘 · 6 套透明皮肤 · 三挡心率阈值变色 · 本地持续心率时间线</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/preview-cam.png" alt="自适应矢量摄像头边框工作台" width="100%" /><br />
      <sub><strong>📷 自适应矢量摄像头框工作台 (<code>/cam</code>)</strong><br />9-Slice 自由拉伸 · 锁定比例与等比缩放 · 实时同步 OBS 浏览器源</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/preview-android-app.png" alt="MiBand Pulse Android 手机端 v1.3.2 实机截图" width="88%" /><br />
      <sub><strong>📱 Android 手机端 · MiBand Pulse v1.3.2 实机运行图</strong><br />实时心率仪表盘 &amp; LIVE ECG 波形 · 6 套皮肤与电脑 3030 双向秒同步 · 一键扫描手环 9 Pro</sub>
    </td>
  </tr>
</table>

---

## 一键安装与启动 · Install & Quick Start

### 🤖 方式一（推荐）：一句话让 AI 自动运行电脑端中继 · One-Prompt AI Setup

> 打开 **Google Antigravity** / **Claude Code** / **Codex** / **Cursor** 对话框，**直接把下面这句话发给 AI**，它会自动帮你克隆并启动电脑端 OBS 心率中继服务，并把手机端 APK 下载地址和 OBS 浏览器源配置直接发给你：

```text
请帮我克隆并启动 https://github.com/LEFTX1/miband-obs-live 的电脑端 OBS 心率中继服务，同时告诉我手机端 APK 下载链接和 OBS 浏览器源配置地址。
```

**English Prompt:**

```text
Please clone https://github.com/LEFTX1/miband-obs-live, start the local OBS heart rate relay server, and give me the Android APK download link and OBS Browser Source URL.
```

### 📱 Android 手机端 APK 下载（v1.3.2）

| 下载渠道 | 适用网络 | 直达链接 |
| :--- | :--- | :--- |
| 🚀 **国内加速镜像（推荐）** | 国内直连 | [立即下载 MiBandPulse-v1.3.2-release.apk (ghfast)](https://ghfast.top/https://github.com/LEFTX1/miband-obs-live/releases/download/v1.3.2/MiBandPulse-v1.3.2-release.apk) |
| ⚡ **国内加速镜像（备用）** | 国内直连 | [立即下载 MiBandPulse-v1.3.2-release.apk (gh-proxy)](https://gh-proxy.com/https://github.com/LEFTX1/miband-obs-live/releases/download/v1.3.2/MiBandPulse-v1.3.2-release.apk) |
| 🌐 **GitHub Releases 官方** | 全部版本与更新日志 | [前往 Releases 页面](https://github.com/LEFTX1/miband-obs-live/releases/latest) |

> **OBS 浏览器源配置地址**：
> - 手机直连模式：`http://<手机IP>:3030/?obs=1`
> - 电脑双向推流模式：`http://127.0.0.1:3030/?obs=1`（心率叠加） · `http://127.0.0.1:3030/cam?obs=1`（摄像头边框）

---

## 核心特性

- **免 AuthKey 直连**：开启手环「设置 → 心率广播」即可连接，兼容**提前开启广播**与**连接后再开广播**（自动刷新 GATT 缓存 + 监听 `onServiceChanged` + 自动重连随机 MAC 轮转）。
- **双通道局域网 + 双向样式同步**：
  - **手机直连模式**：手机内置 HTTP/1.1 + RFC 6455 WebSocket + SSE + 长轮询 + JSONP（端口 `3030`），OBS 直接嵌入 `http://<手机IP>:3030/?obs=1`。
  - **电脑双向反向推流**：当手机开启 VPN 或路由器开启 AP 隔离挡住入站时，手机端开启「双向推流到电脑 3030」，主动连接电脑端 `overlay/preview-server.mjs`（`ws://<电脑IP>:3030/ws-relay`），OBS 直接填 `http://127.0.0.1:3030/?obs=1`，并在手机与电脑网页间双向同步皮肤配置。
- **6 套透明 OBS 叠加主题**：`极简霓虹 (neon)`、`ECG 心电 (ecg)`、`赛博 HUD (cyber)`、`磨砂卡片 (glass)`、`运动圆环 (ring)`、`像素复古 (pixel)`，支持 OBS「交互 (Interact)」模式实时调参。
- **云端多镜像自更新**：内置零服务器多镜像更新引擎（`ghfast.top` / `gh-proxy.com` / `jsDelivr` / `raw.githubusercontent`），校验 `PK` 魔数与 `SHA-256`，支持跨版本合并更新日志并直装升级。

---

## 构建与测试

```bash
cd android
gradle testDebugUnitTest assembleDebug assembleRelease
```

电脑端中继 / 样式预览服务：

```bash
node overlay/preview-server.mjs
```
