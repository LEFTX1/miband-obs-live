# MiBand Pulse · 小米手环 9 Pro → OBS 局域网实时心率叠加

专为**无蓝牙电脑主播**打造的纯本地 / 局域网实时心率直播方案：

```text
小米手环 9 Pro (BLE 0x180D / 0x2A37) ──▶ 手机 MiBand Pulse ──▶ 同 Wi-Fi / 反向双向推流 ──▶ OBS 透明浏览器源
```

## 核心特性

- **免 AuthKey 直连**：开启手环「设置 → 心率广播」即可连接，兼容**提前开启广播**与**连接后再开广播**（自动刷新 GATT 缓存 + 监听 `onServiceChanged` + 自动重连随机 MAC 轮转）。
- **双通道局域网 + 双向样式同步**：
  - **手机直连模式**：手机内置 HTTP/1.1 + RFC 6455 WebSocket + SSE + 长轮询 + JSONP（端口 `3030`），OBS 直接嵌入 `http://<手机IP>:3030/?obs=1`。
  - **电脑双向反向推流**：当手机开启 VPN 或路由器开启 AP 隔离挡住入站时，手机端开启「双向推流到电脑 3030」，主动连接电脑端 `overlay/preview-server.mjs`（`ws://<电脑IP>:3030/ws-relay`），OBS 直接填 `http://127.0.0.1:3030/?obs=1`，并在手机与电脑网页间双向同步皮肤配置。
- **6 套透明 OBS 叠加主题**：`极简霓虹 (neon)`、`ECG 心电 (ecg)`、`赛博 HUD (cyber)`、`磨砂卡片 (glass)`、`运动圆环 (ring)`、`像素复古 (pixel)`，支持 OBS「交互 (Interact)」模式实时调参。
- **云端多镜像自更新**：内置零服务器多镜像更新引擎（`ghfast.top` / `gh-proxy.com` / `jsDelivr` / `raw.githubusercontent`），校验 `PK` 魔数与 `SHA-256`，支持跨版本合并更新日志并直装升级。

## 构建与测试

```bash
cd android
gradle testDebugUnitTest assembleDebug assembleRelease
```

电脑端中继 / 样式预览服务：

```bash
node overlay/preview-server.mjs
```
