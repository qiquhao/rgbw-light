# 协议说明

本协议通过分析「机智水族」APP（com.gizwits.aquaticT 1.3.79）的 BLE 通道与 `libGizWifiDaemon.so` 的 P0 编解码行为得到，并在真机上验证可用。

## BLE GATT

| 项 | UUID |
| --- | --- |
| 服务 | `0000abf0-0000-1000-8000-00805f9b34fb` |
| 特征（写 + 通知） | `0000abf7-0000-1000-8000-00805f9b34fb` |

连接后请求 MTU（515），单包按 `MTU-3` 分片写入，片间隔约 60 ms。

## 广播解析

扫描响应里的 Manufacturer Data（AD type 0xFF）拼接后：

- 长度 22–24 字节为旧格式：AD 17 字节含 16 字节 productKey；AD 25 字节含 8 字节 MAC + 16 字节 productKey；AD 2 字节为工作状态
- 长度大于 24 字节为新格式 TLV：`len + data`
  - `len 6..8`：MAC
  - `len 16`：productKey
  - `len 1`：标志位，bit0 工作状态，bit1 为 1 表示无需鉴权（`needAuth = ((flag >> 1) & 1) == 0`）

## 帧格式

```
00 00 00 03 | varint(len) | flag(1) | cmd(2, 大端) | content
```

- `len` = flag(1) + cmd(2) + content 长度，LEB128 编码
- flag：`0x00` 普通；`0x01` 带 DID 或回复带长度

### 命令

| cmd | 方向 | 说明 |
| --- | --- | --- |
| `0x0006` | App → 设备 | 请求 passcode（content 空） |
| `0x0007` | 设备 → App | 返回 passcode（content 为 passcode 原始字节） |
| `0x0008` | App → 设备 | 登录（content = passcode） |
| `0x0009` | 设备 → App | 登录结果，`content[0] == 0` 成功 |
| `0x0093` | App → 设备 | 写 / 读 P0，content = sn(4B 大端) + P0 |
| `0x0093` / `0x0094` | 设备 → App | 回复：content = sn(4) + P0；flag=1 时多 2 字节长度（content[4..5]）再跟 P0 |
| `0x0091` | 设备 → App | 主动上报，content 即 P0 |

## P0（var_len，packetVersion 0x00000004）

```
0x11 | flags(ceil(N/8) 字节) | bool 位段 | uint8 / uint16 / uint32（大端） | binary
```

- 数据点按 id 顺序排列，N = 数据点数量（本系列为 34 或 35，flags 固定 5 字节）
- flags：第 i 个数据点对应第 i 位（位小端），整体字节序反转后发送
  - 例：仅 onOff（id 0）置位 → `00 00 00 00 01`
- bool 位段：按数据点顺序把置位的 bool 值按 LSB first 打包
- 数值：按数据点顺序写入，uint16 / uint32 大端
- binary：原始字节，长度固定
- 读取全部状态：P0 = `12 FF FF FF FF FF`
- `mode`、`deviceType` 有 `addition = 1`：发送时 `x = y - 1`，接收时 `y = x + 1`

### 数据点（水族灯）

| id | 名称 | 类型 | 长度 |
| --- | --- | --- | --- |
| 0 | onOff | bool | 1 bit |
| 1 | mesh | bool | 1 bit |
| 2 | remark4 | bool | 1 bit |
| 3 | haveColour | uint8 | 1 |
| 4 | nodeNum | uint8 | 1 |
| 5 | mode | uint8（addition 1） | 1 |
| 6 | deviceType | uint8（addition 1） | 1 |
| 7 | remark1 | uint8 | 1 |
| 8 | remark2 | uint8 | 1 |
| 9 | remark5 | uint8 | 1 |
| 10 | remark6 | uint8 | 1 |
| 11–22 | nodeTime1..12 | uint16 | 2 |
| 23 | timestamp | uint32 | 4 |
| 24–31 | colour1..8 | binary | 18 |
| 32 | cycleDate | binary | 7 |
| 33 | remark3 | binary | 10 |
| 34 | SaveLight / mesh_group（因产品而异，可忽略） | binary | 12 / 36 |

### 控制语义

- 手动调光（色彩页滑条 / 色盘）：`{onOff:true, mode:19, remark2:2, colour1..4[17]=亮度}`
  - RGBW 对应 colour1=R、colour2=G、colour3=B、colour4=W
  - 亮度索引为 `mode - 2`，手动模式 mode 19 即索引 17
- 开关灯：`{onOff:true/false}`
- 情景：`{onOff:true, mode:情景值, remark2:2, colourN[mode-2]=预设值}`
- 定时：
  1. 先发 `{nodeNum, nodeTime1..N, cycleDate(7B), timestamp, remark1(1=跳变 2=渐变), remark3(10B 0)}`
  2. 再发 `{mode:1, colourN[i]=第 i 个节点亮度}`
  - `cycleDate` 全 0 表示执行一次；7 字节对应周一到周日
- 退出定时：`{mode:19, remark2:2}`

## 设备回报与滑条回弹

设备在写入后会先回报旧状态或延迟回报。APP 端采用乐观更新：发送后 4 秒内忽略与下发值不一致的回报，4.2 秒后主动读取一次状态同步真实值。
