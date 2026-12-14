# 桃花源（PeachGallery）

一款基于 Jetpack Compose 的本地相册与视频播放器 Android 应用。所有媒体都来自设备本机存储，不上传云端。

## 功能特性

### 图片与视频浏览

- 底部导航在「图片 / 视频」两个标签间切换，按文件夹分组展示，支持调整文件夹卡片列数（2~5 列）。
- 媒体网格列数可调（1~8 列），支持按创建时间、修改时间、文件大小排序（升序 / 降序），图片还可按天分组显示。
- 图片查看器支持捏合缩放与拖动；视频使用 ExoPlayer 播放。

### 图片幻灯片

- 可调播放间隔（2~30 秒）、背景音乐；播放顺序有**顺序循环 / 随机**两种，由底部模式按钮切换。
- 底部菜单：**上一张 / 播放暂停 / 下一张 / 播放模式（顺序循环·随机） / 移动 / 删除**。
- 设置按钮在左上角，退出在右上角；删除只弹出一次 Android 系统确认。
- 支持把图片移动到指定相册。

### 视频播放

- 画面**完整显示**：按视频宽高比等比缩放，整帧可见，不裁剪、不拉伸，多余区域留黑边。
- 底部菜单与图片幻灯片一致：**上一张 / 播放暂停 / 下一张 / 播放模式 / 移动 / 删除**。
- 播放模式有三种：**单个循环 / 顺序循环 / 随机**，点模式按钮依次切换，图标随之变化。
- 白色窄进度条，可拖动跳转；左右滑动画面快进 / 快退。
- 上下滑动调亮度 / 音量，支持视频截图、横竖屏切换。
- 截图按钮在右上角，设置按钮在左上角；删除只弹一次系统确认，确认后从播放列表移除该文件并继续按当前模式播放。

### 重复图片清理

- 基于感知哈希扫描相似图片，按组展示，勾选后批量删除，也可忽略指定分组。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- AndroidX Media3（ExoPlayer）播放视频
- Coil 加载图片与视频缩略图
- ExifInterface 读取媒体元信息
- Kotlin 协程
- Gradle 8.13，JDK 17

## 环境要求

- Android Studio（建议 Ladybug 或更高版本）
- JDK 17
- Android SDK Platform 35
- 设备 / 模拟器：Android 13（API 33）及以上（`minSdk 33`，`targetSdk 35`）

## 构建

用 Android Studio 打开项目根目录，同步 Gradle 后直接运行到设备即可。

命令行构建（仓库未包含 `gradlew` 脚本，需使用本机 Gradle 8.13）：

```bash
gradle assembleDebug     # 调试包
gradle assembleRelease   # 正式包（使用 debug 签名，仅供本地安装）
```

产物路径：

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

> 注意：release 构建复用了 debug 签名，方便直接安装测试，但不适合上架应用商店。正式发布请配置自有签名。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` | 读取本机图片、视频和幻灯片背景音乐 |
| `MANAGE_EXTERNAL_STORAGE` | 把媒体文件移动到其他相册（重命名磁盘文件） |

首次启动会引导授权；「所有文件访问权限」用于移动功能，不授权也不影响浏览和播放。

## 项目结构

```
app/src/main/java/com/zhouxianglh/gallery/
├── MainActivity.kt            # 应用入口
├── data/                      # 媒体扫描、删除/移动、偏好设置、感知哈希
├── model/                     # 数据模型、日期与排序工具
├── ui/                        # 各功能页面与 ViewModel
│   └── components/            # 通用组件（相册选择、权限 dialog、缩略图等）
└── util/                      # 上下文扩展
tools/                         # 图标与测试素材生成脚本
```

## 许可证

[Apache License 2.0](LICENSE)
