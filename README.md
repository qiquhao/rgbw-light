# 水族灯（RGBW 蓝牙水族灯精简控制 APP）

针对机智水族（Gizwits）蓝牙 RGBW 水族灯的极简安卓客户端，不依赖机智云账号和云端，本地 BLE 直连控制。

- 包名：`com.qiquhao.rgbwlight`
- 版本：v1.7（versionCode 8）
- 体积：约 640 KB
- 最低系统：Android 8.0（API 26）
- 签名：自签（LCS），仅供个人使用与学习交流

## 功能

- 蓝牙扫描、自动连接 / 列表选择，GATT 服务 `0xabf0` / 特征 `0xabf7`
- 色彩页：HSV 色盘、6 个固定色块、6 个自定义色块（本地保存）、亮度滑块（按比例缩放 R/G/B/W）、R/G/B/W 四路 1–100 滑条、电源开关
- 情景页：11 个预设情景（海水、溪流、黄昏、雷龙、七彩、鹦鹉、红草、绿草、金鱼、红龙、锦鲤）+ 6 个自定义情景（添加 / 长按删除 / 重置）
- 简易定时：开灯时间、关灯时间、循环（执行一次 / 每天 / 周一至周五 / 周末），一键开启 / 关闭
- 定时：最多 12 个时间点，每个时间点单独设置 R/G/B/W 亮度，支持星期重复、渐变 / 跳变，保存并启用
- 自动检查更新：主源分发站，备用源 GitHub Releases，发现新版本可一键下载安装；长按标题或扫描页「检查更新」手动检测
- 返回键二次确认（2 秒内再按一次才退出），所有提示使用气泡弹窗
- 滑条乐观更新：发送后 4 秒内忽略旧回报，避免滑条回弹

## 安装

下载 [release/rgbw-light-v1.7.apk](release/rgbw-light-v1.7.apk)，允许安装未知来源应用后安装。

首次打开需要授予「附近设备 / 蓝牙」权限并开启蓝牙。如果原版「机智水族」APP 正在连接该灯，请先退出原 APP。

## 兼容设备

支持使用机智云 `var_len` v4 数据点协议、同一套水族灯数据点（onOff / haveColour / mode / colour1..8 等）的蓝牙水族灯，已知产品 PK：

- `1bddf9a6c43145be81c8a7f90955b613`
- `894de26ffc1d440289de868227c9a45e`
- `f718cd32e84d42cc968b27a1c59af1d0`
- `783c25d61c0f49a1b4f74cfee3db0337`
- `599605dad42045d4aab258e9f08bb7b0`
- `7b000da4ca4f4270b46a802bc5def44b`

扫描时也会列出其他广播了机智云产品 PK 的 BLE 设备，按相同数据点布局尝试控制。

## 协议说明

详见 [PROTOCOL.md](PROTOCOL.md)。要点：

- BLE 帧：`00 00 00 03` + varint 长度 + flag + cmd(2B) + content
- 握手：`0x0006` 取 passcode → `0x0007` 返回 → `0x0008` 登录 → `0x0009` 返回 `00`
- 控制：`0x0093`，content = sn(4B) + P0；设备上报走 `0x0091`
- P0（var_len v4）：`0x11` + 5 字节 flags + bool 位段 + uint8/16/32 大端 + binary
- 手动调光：`{onOff:true, mode:19, remark2:2, colour1..4[17]=亮度}`
- 情景：`mode=情景值`，亮度写入 `colourN[mode-2]`
- 定时：先发 `nodeNum / nodeTime1..12 / cycleDate / timestamp / remark1 / remark3`，再发 `mode=1 + colourN[i]=节点值`

## 目录结构

```
rgbw-light/
├── app/
│   ├── AndroidManifest.xml
│   ├── res/                 资源（图标、情景图、字符串）
│   └── src/com/qiquhao/rgbwlight/
│       ├── MainActivity.java    四个页签界面与逻辑
│       ├── BleLight.java        BLE 连接与 P0 编解码
│       ├── ColorWheelView.java  HSV 色盘
│       └── TabIconView.java     底部导航图标
├── build.sh                 构建脚本（aapt2 + javac + d8 + apksigner）
└── release/                 已编译 APK
```

## 构建

需要：

- JDK（javac / java）
- Android SDK：`android.jar`、build-tools 的 `aapt2`、`d8.jar`、`apksigner.jar`
- 自己的签名 keystore

修改 `build.sh` 顶部的 `AAPT2`、`ANDROID_JAR`、`D8`、`APKSIGNER` 与签名参数后执行：

```sh
sh build.sh
```

脚本在 `out/` 生成未签名 APK，并在项目根目录输出 `app-release.apk`。

## 免责声明

- 本项目仅供个人学习、研究与技术交流，请勿用于商业用途。
- 本项目与机智云（Gizwits）及其相关厂商无任何关联，未获得任何官方授权。
- 使用本软件造成的设备损坏、数据丢失或其他任何后果由使用者自行承担。
- 协议为对公开 APP 的兼容性分析结果，若原厂固件升级导致协议变化，本项目不保证持续可用。

## 二创声明

- 欢迎 Fork、提交 PR 和二次开发，转载请注明来源并保留本声明。
- 二次分发请勿删除本免责声明与二创声明。

## 联系作者

微信：duiin66
