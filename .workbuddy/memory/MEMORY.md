# Base64 Tool 项目记忆

## 项目信息
- 路径: `E:\AI_Coding_File\App_Base64\`
- 类型: Android App (Base64 编解码工具)
- 包名: com.base64.tool
- 技术栈: Kotlin + Material 3, AGP 8.5.2 + Gradle 8.7, minSdk 26 / targetSdk 34
- 主题色: #39C5BB, 深浅模式跟随系统

## 架构
- 单 Activity + BottomNavigationView + 3 Fragment (Encode/Decode/Batch) + Jetpack Navigation
- MVVM-lite: Fragment + ViewModel + StateFlow, 无 DI 框架
- 文件操作全走 SAF, 无需存储权限
- Base64 用 java.util.Base64, 批量用流式 wrap()/unwrap() 避免 OOM

## 关键设计决策
- 加密块大小必须是 3 的倍数 (24576) 否则拼接时产生中间 padding
- 解密时自动清理粘贴的换行/空格, 标准解码失败自动回退 URL-safe
- 文本/二进制检测: null字节→UTF-8解码→控制字符比例>5%→binary
- 批量加密: photo.jpg → photo.jpg.txt; 批量解密: photo.jpg.txt → photo.jpg
- gradle-wrapper.jar 未创建(二进制), 需 Android Studio 自动补全

## 用户偏好
- 开发环境: Android Studio
- 最低版本: Android 8.0 (API 26)
- 每次完成任务后必须主动告知改动内容和结果，不要沉默让用户自己猜
