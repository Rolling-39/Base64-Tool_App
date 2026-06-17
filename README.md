# Base64 Tool

一个 Android Base64 编解码工具 App，支持单文件/文本加解密、批量文件夹处理、图片解码预览。

[![minSdk](https://img.shields.io/badge/minSdk-26-blue)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-purple)](https://kotlinlang.org/)
[![Material](https://img.shields.io/badge/Material-3-39C5BB)](https://m3.material.io/)

## 功能

### 加密
- 按钮切换「加密文本」/「加密文件」模式
- 文本模式：输入文本 → Base64 → 一键复制 + 另存为文本文件
- 文件模式：选择文件 → Base64 → 另存为文本文件（不显示结果，防 OOM）
- 大文件（>10MB）弹窗警告

### 解密
- 按钮切换「解密文本」/「解密文件」模式
- 文本模式：粘贴 Base64 → 解码为文本 → 一键复制
- 文件模式：粘贴或从文本文件加载 Base64 → 自动检测图片（直接显示）/ 二进制（另存为）
- 加载文件内容不塞入输入框，规避大文本渲染 OOM

### 批量
- 选择文件夹 → 加密（每个文件 → `原名.txt`）/ 解密（`原名.txt` → 去掉 `.txt` 还原）
- 实时进度条 + 文件数量统计 + 成功/失败/跳过计数
- 支持取消 + 完成后 Snackbar 通知

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 | Kotlin 1.9.24 |
| UI | Material Design 3, DayNight 深浅模式 |
| 架构 | MVVM-lite, Fragment + ViewModel + StateFlow |
| 编译 | AGP 8.5.2, Gradle 8.7, compileSdk 34 |
| 最低版本 | minSdk 26 (Android 8.0), targetSdk 34 |
| 文件操作 | SAF (Storage Access Framework), 无需存储权限 |
| Base64 | `java.util.Base64`, 流式 `wrap()`/`unwrap()` 防 OOM |

## 构建

```bash
# 用 Android Studio 打开项目文件夹即可自动 Sync
# 或命令行：
./gradlew assembleDebug
```

> **注意**：`gradle/wrapper/gradle-wrapper.jar` 为二进制文件未入库，Android Studio 打开后自动补全。

## 项目结构

```
app/src/main/java/com/base64/tool/
├── App.kt                    # Application
├── MainActivity.kt           # 单 Activity + BottomNavigationView
├── ui/
│   ├── encode/               # 加密：EncodeFragment + EncodeViewModel
│   ├── decode/               # 解密：DecodeFragment + DecodeViewModel
│   └── batch/                # 批量：BatchFragment + BatchViewModel + ResultAdapter
├── data/
│   ├── prefs/SettingsRepository.kt   # SharedPreferences
│   └── model/BatchResult.kt          # 批量结果模型
└── util/
    ├── Base64Utils.kt        # 编解码 + 流式
    ├── FileUtils.kt          # SAF 读写 + 文件列表
    ├── ContentDetection.kt   # 文本/二进制启发式检测
    ├── ClipboardUtils.kt     # 剪贴板
    ├── SafPermission.kt      # SAF 持久化权限
    └── SnackbarUtils.kt      # 主题统一 Snackbar
```

## 设计要点

- 加密块大小 24576（3 的倍数），保证分块拼接正确
- 解密自动清理换行/空格，标准解码失败回退 URL-safe
- 文本检测：null 字节 → UTF-8 解码 → 控制字符 >5% → 判定二进制
- 图片解码：`BitmapFactory` 边界检测后直接显示 ImageView
- 超大结果显示截断（3000/5000 字符），完整内容存 ViewModel 供复制/保存
- Snackbar 统一主题色 `#39C5BB` + `setAnchorView` 防遮挡底部导航

---

© Rolling
