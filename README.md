# Telegram Android 独立音视频原型 0.3 · GPL-2.0-or-later

这是从 Telegram Android UI 源码拆出的可运行原型，不是换颜色的系统播放器。音频和视频都不依赖 Telegram 客户端、聊天消息、账号、主题单例或服务器。播放使用 AndroidX Media3。

## 原版 UI 和独立适配

| 界面 | 源码复用与适配 |
| --- | --- |
| 音频 | 从 `AudioPlayerAlert` 抽出标题切换，从 `SeekBarView` 抽出进度绘制分支，保留 `PlayPauseDrawable` 动画及原主题关键帧；迷你条、面板和列表共享播放会话。使用独立的 `Track` 对接，不读取账号或消息。 |
| 视频 | 采用 `PhotoViewer` 圆形中央播放控件和 48 dp 底栏布局；复用原版播放按钮动画，移植 `VideoPlayerSeekBar` 连续轨及 `VideoForwardDrawable` 双击跳转动效。控件闲置自动收起为细进度线。 |

源码位置和改动说明见 `UPSTREAM.md`。没有移植所有 Telegram 界面。聊天、分享至个人资料、章节/拖动缩略图、投屏、画中画均未包含。音频封面 URI 可随播放元数据传递，Demo 面板显示通用的封面占位。没有使用 Telegram 商标或样例视频。

0.3 音频用原版返回、搜索、更多、播放顺序和迷你条关闭图标；视频用原版返回、设置、更多和全屏图标。设置和更多菜单只显示独立播放器可执行的操作。快速点两次视频左侧或右侧三分之一，分别跳退或跳进 10 秒；中央区域不跳转。音频继续使用上一首／下一首。

## 运行与接入

用 Android Studio 打开目录，选 JDK 17 / Android SDK 36 和 `demo` 启动配置。也可构建：

```sh
./gradlew :demo:assembleDebug :player:assembleRelease
```

- 音频：在 Activity 可见期间通过 `AudioClient.connect(context)` 取得会话，再让 `AudioPanel.bind(controller)`。通过 `AudioClient.play(controller, tracks, index)` 加载队列。停止显示时解绑并释放 UI 的 controller future，不释放服务里的播放器。
- 视频：把 `VideoPanel` 放入 Activity 或 Fragment，调用 `load(VideoSource, positionMs, playNow)`。宿主用 `Host.setFullscreen` 处理系统栏和旋转，切换时保持同一个面板与播放器。宿主在离开时按需暂停、销毁时调用 `release()`。默认 Demo 的视频退到后台会暂停，回到界面续播。
- Demo 支持内置样例、系统文件选择器、HTTPS 媒体直链。在线输入只支持直接媒体，不解析网页。普通 Android 文件 Uri 授权不承诺跨重启有效。
- AAR 不内嵌 Media3 依赖。建议在遵守 GPL 的项目里作为 Gradle module 接入参考实现，不直接集成到现有闭源 App。

## 验证入口

`verify/smoke.py`、`verify/video_smoke.py` 支持指定模拟器。测试视频由 `verify/make_video.py` 生成，烧录时间码，用于看清拖动进度、全屏和旋转是否导致重置。


## 作为 Maven / JitPack 依赖

发布候选为 `v0.3.0`，只发布 `:player` 的 release AAR、POM 和源码 JAR；`:demo` APK 不进 Maven 仓库。对应版本完整源码（含 Gradle 构建文件、原始可编辑资源与归属说明）应随 GitHub Release 提供。源码 JAR 不是完整源码包的替代。独立样例 APK 和库保持 GPL，依赖不会改变许可证。

用 JDK 17 本地验证发布：

```sh
./gradlew :player:publishReleasePublicationToMavenLocal
```

公开仓库确认并推送版本标签后，在使用方 Gradle 的 repositories 添加 `maven { url = uri("https://jitpack.io") }`，并使用 JitPack 显示的坐标。多模块单独引用格式如下（占位符不可直接使用）：

```groovy
implementation 'com.github.<GitHub账号>.<仓库名>:player:v0.3.0'
```

官方构建说明：https://docs.jitpack.io/android/
