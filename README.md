# Base64 Tool (Android)

Android Base64 编解码工具，流式引擎 + Material 3 主题，支持 GB 级大文件处理。

[![minSdk](https://img.shields.io/badge/minSdk-26-blue)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-purple)](https://kotlinlang.org/)
[![Material](https://img.shields.io/badge/Material-3-39C5BB)](https://m3.material.io/)

## 功能

### 加密
- 文本/文件模式切换，手动分块编码（512KB chunk），GB 级不卡顿
- 文件模式：流式编码直存缓存，**零内存占用**，完成后可另存
- 百分比进度条 + 实时耗时显示 + 取消按钮
- 输出文件保留原名（`photo.jpg` → `photo.jpg.txt`）

### 解密
- 文本/文件模式切换，粘贴或加载 Base64 文本文件
- 文件模式：流式解码到临时文件 → **30+ 格式魔数检测** → 另存自动加扩展名
- 图片格式自动识别并预览（JPG/PNG/GIF/WebP/BMP 等）
- 百分比进度条 + 耗时显示 + 取消按钮
- 保留原名（`photo.jpg.txt` → `photo.jpg`）

### 批量
- 文件夹批量加密/解密，**双重进度条**（总文件数 + 当前文件字节百分比）
- 每文件耗时 + 总耗时统计
- 成功/失败/跳过计数 + 取消按钮
- 解密自动检测格式并重命名

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 | Kotlin 1.9.24 |
| 构建 | AGP 8.5.2, compileSdk 34, minSdk 26 |
| UI | Material Design 3, ViewBinding |
| 架构 | MVVM-lite (Fragment + AndroidViewModel + StateFlow) |
| 导航 | Jetpack Navigation + BottomNavigationView |
| 文件操作 | SAF (Storage Access Framework), DocumentFile |
| Base64 | `java.util.Base64` 批量分块模式（非 wrap 流式） |
| 格式识别 | 魔数检测 30+ 格式 (PNG/JPEG/PDF/ZIP/MP3/MP4/EXE 等) |
| 依赖 | 零第三方核心依赖，仅 AndroidX + Material |

## 构建

Android Studio 打开项目 → Build → Build APK

---

© Rolling
