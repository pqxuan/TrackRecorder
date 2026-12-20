# 轨迹记录仪精简版 · TrackRecorder Lite

在 Android 手机上记录一趟行程，沿时间轴回看走过的路，再把它做成地图动画，或把路线和仪表叠到行车录像上。已有带时间戳的 GPX 文件，也可以直接导入制片。

**[下载精简版 APK · 351 KiB](https://github.com/pqxuan/TrackRecorder/raw/refs/heads/lite/downloads/TrackRecorder-Lite-0.19.3-lite.1.apk)** · [v0.19.3-lite.1 试用版说明](https://github.com/pqxuan/TrackRecorder/releases/tag/v0.19.3-lite.1) · Android 8.0+ · [功能截图](#功能截图) · [从源码构建](#从源码构建) · [数据与隐私](#数据与隐私) · [许可与鸣谢](#许可与鸣谢)

安装包 SHA-256 为 `2e874ef8f13e3ccd8dba9eb0193b255a87fde1191aa06d1a21e126d8ccf6713e`。

## 精简版与原版共存

精简版基于 [原版 v0.19.3](https://github.com/pqxuan/TrackRecorder/releases/tag/v0.19.3)，底栏保留「记录」和「行程」，移除网约车订单、收入统计、截图识别和离线识图模型。安装包共 359,278 字节，比原版缩小约 99.23%。需要订单功能可使用[原版](https://github.com/pqxuan/TrackRecorder/tree/main)。

- **安装**　保留原版，安装精简版后打开蓝色图标「轨迹记录仪精简版」。包名为 `cn.roadlog.lite`。两个版本的权限、设置和本机数据相互独立，首次使用请单独授权。
- **导入行程**　在原版导出备份，再到精简版「设置 → 备份与迁移 → 选择备份并预览」，核对后恢复。只导入已保存的行程、轨迹数据和地图视频设置，跳过订单。请保留原版完整备份，录像与成片需另存。两版不会自动同步。
- **试拍**　使用一个版本录像时，请先结束另一个版本的录像，避免争用相机。

> [!IMPORTANT]
> **免责声明 · 设备兼容性**
>
> 不同机型和系统的相机、定位及后台管理策略存在差异，行车录像和轨迹记录的稳定性尚未在所有设备上充分测试。正式使用前，请先在自己的设备上试录一段行程，锁屏一段时间后再结束记录，确认轨迹完整、原片能正常播放且时间水印准确。

## 功能截图

以下截图来自原版 v0.18.4 的模拟行程，展示两个版本共有的功能。精简版底栏仅有「记录」和「行程」。

### 行车记录仪预览

横屏时可全屏查看车速、里程、指南针和已录路线。竖屏时可切换地图与实景，也能暂停或结束记录。

<p align="center">
  <a href="media/screenshots/dashcam.jpg"><img src="media/screenshots/dashcam.jpg" width="75%" alt="横屏全屏预览，显示时间、海拔、坡度、指南针、累计里程、已录路线和车速"></a>
  <a href="media/screenshots/viewfinder.png"><img src="media/screenshots/viewfinder.png" width="23%" alt="竖屏记录页，横向取景框下方有地图、实景、锁定横屏和全屏按钮"></a>
</p>

*道路画面由 AI 生成，用于模拟相机输入。仪表由应用的 [DashHud](app/src/main/java/cn/roadlog/DashHud.java) 绘制。*

### 记录、回放与导出

记录时查看当前位置和已走路线，结束后拖动时间轴回看行程。选择「导出视频」，即可切换主题并预览成片。

<p align="center">
  <a href="media/screenshots/recording.png"><img src="media/screenshots/recording.png" width="32%" alt="记录页的实时轨迹、定位状态、累计里程和有效记录时长"></a>
  <a href="media/screenshots/replay.png"><img src="media/screenshots/replay.png" width="32%" alt="行程详情页的地图回放、时间轴、断段提示和导出选项"></a>
  <a href="media/screenshots/theme-picker.png"><img src="media/screenshots/theme-picker.png" width="32%" alt="导出视频页的主题选择器，正在预览夜景中的赛博霓虹主题"></a>
</p>

### 视频渲染自定义

在「自定义编辑」中调整路线和标记，设置镜头的转弯偏移，或合并指南针和小地图。顶部预览会同步更新。

<p align="center">
  <a href="media/screenshots/route-style.png"><img src="media/screenshots/route-style.png" width="32%" alt="复古纸图的轨迹与标记设置，调整路线色、宽度和行驶标记"></a>
  <a href="media/screenshots/camera-follow.png"><img src="media/screenshots/camera-follow.png" width="32%" alt="暗夜青的镜头与跟拍设置，选择车头朝上，调整转弯偏移、动感和倾斜角"></a>
  <a href="media/screenshots/components.png"><img src="media/screenshots/components.png" width="32%" alt="钢笔线稿的画面组件设置，选择指南针样式、小地图形状和大小，并开启合并指南针"></a>
</p>

<details>
<summary>展开对比同一段路线的六种渲染主题</summary>

<p align="center">
  <a href="media/themes.png"><img src="media/themes.png" width="620" alt="同一段模拟行程在钢笔线稿、赛博霓虹、工程蓝图、复古纸图、清新日间和暗夜朱砂六种主题下的预览"></a>
</p>

左上图把指南针与全程小地图合在一起，右上图用方形小地图显示已走路段。

</details>

底图由 [OpenFreeMap](https://openfreemap.org/) 提供，© [OpenMapTiles](https://openmaptiles.org/) © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。

## 做出第一段视频

1. **选择行程**　打开「行程 → 导入 GPX」，选择含时间戳的 GPX 文件。也可在「记录」页授权精确定位和通知，点「开始记录」，到达后点「结束并保存」。
2. **查看轨迹**　进入行程详情，拖动时间轴回看位置和速度。暂停、定位中断等缺口会分段显示。需要原始坐标时，选择「导出原始 GPX」。
3. **调整画面**　打开「导出视频」，从 15 套主题中选一套。想让镜头朝前，在「镜头与跟拍」选「车头朝上」并调节转弯偏移。在「画面组件」中可以开启全程小地图，选择圆形或方形，搭配旋转刻度的指南针。各主题的调整会按行程分别保存。
4. **预览和保存**　点「预览 5 秒」查看效果，再选 15、30、60 或 90 秒。暂停或结束记录后，保持应用在前台完成导出。地图视频为竖版 MP4，720 × 1280、24 fps、H.264。

## 把路线放进行车录像

在「设置 → 行车录像」打开「记录轨迹时同步录像」。开始或继续记录会启动所选镜头，暂停或结束会保存当前片段。原片为横版静音视频。开启实时预览后，竖屏显示横版取景框，横屏等比铺满。

**新录像始终写入拍摄日期和时间，无法关闭**。时间取自手机系统，关闭预览或暂时没有 GPS 信号时也会写入。录制前请核对手机时间。

| 想要的效果 | 操作 |
| --- | --- |
| 选择镜头 | 「录像镜头」默认优先选视野最宽的后置镜头，也可手动选择系统开放的其他镜头。切换镜头后请重新选择录像规格 |
| 调整分辨率和帧率 | 在「录像规格」先选分辨率，再选目标帧率，最高 120 fps。可选档位取决于镜头和编码器，实际帧率还会受光线和温度影响。高速模式下预览最高约 30 fps |
| 原片写入仪表 | 在「写入原片」选择「时间和指南针」或「时间和全部已选行程水印」。选择后者可在「编辑行程水印」中配置车速、里程、小地图、指南针、海拔、坡度和文字。行程数据需同步记录轨迹 |
| 录像叠加仪表 | 在行程详情拖到目标时刻，点「录像合成」。应用优先匹配本趟片段，有 GPS 校准信息时自动对齐。核对时间后选择水印样式。本机原片已写入的组件会自动跳过，避免重复叠加 |
| 录像叠加路线 | 在「融合导出」选「动态轨迹画中画」。要显示带底图的动画，先生成本趟完整地图视频，再选「同趟地图视频画中画」 |

## 记录和管理

- **长途记录**　在前台启动后可锁屏继续记录。厂商省电策略、定位遮挡、设备发热和剩余空间会影响连续记录。出发前请固定设备，停车后再操作。
- **离线回放**　提前缓存沿线底图，在「设置 → 离线地图」管理空间。断网仍可记录 GPS 和导出 GPX。地图视频缺少瓦片时，需要联网补齐。

## 数据与隐私

行程、录像和诊断记录保存在设备上。应用在记录时还会保存部分电池、省电和息屏状态，用来分析记录质量。查看地图、缓存或制片时，OpenFreeMap 会收到缺失瓦片的请求。地形主题还会向 Amazon S3 请求 Mapzen 高程瓦片。请求范围可能透露大致位置。

- 已写入原片的水印无法单独移除。分享前请检查画面中的路线、车牌和自定义文字。
- 分享地图视频前，可用「隐藏敏感路段」制作副本，再检查起终点、重复经过的位置和画面中的地标。裁剪不会修改原始行程或 GPX。
- 原始 GPX 带精确坐标和时间。**备份文件未经加密**，可能含完整路线和记录时间。备份不含视频，换机或卸载前请另存需要的录像和成片。
- 反馈问题请提供应用版本、Android 版本和复现步骤。请用模拟数据，并遮挡截图中的地址和车牌。

## 从源码构建

准备 JDK 17、Android SDK Platform 36 和 Build-Tools 36.1.0。使用 Android Studio 打开 `lite` 分支的项目根目录，或将环境变量 `ANDROID_HOME` 指向 SDK 后运行以下命令。项目包含 Gradle 8.13 Wrapper，首次构建需联网下载依赖。

```sh
git clone --branch lite --single-branch https://github.com/pqxuan/TrackRecorder.git TrackRecorder-Lite
cd TrackRecorder-Lite
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat :app:assembleDebug`。输出位于 `app/build/outputs/apk/debug/app-debug.apk`。已连接调试设备时可运行 `./gradlew :app:installDebug`。自行构建的调试签名可能与手机中已有版本不同，遇到签名冲突请先备份数据。

| 代码位置 | 主要内容 |
| --- | --- |
| [Android 原生层](app/src/main/java/cn/roadlog/) | 定位和相机前台服务、传感器、数据库、视频编码和合成 |
| [界面与渲染](app/src/main/assets/) | WebView 界面、轨迹时间轴、地图、主题和逐帧绘制 |
| [资源工具](tools/) | 矢量瓦片解码器打包。应用已内置所需资源，常规构建无需 Node.js 或 Python |

## 项目开发者

- **[pqxuan](https://github.com/pqxuan)** 发起并主导项目，负责功能设计和真机测试。
- **Codex**（OpenAI 的 AI 编程助手）参与 Android 功能开发、轨迹视频渲染、问题排查和自动化测试。

## 许可与鸣谢

本项目的原创代码采用 [MIT 许可证](LICENSE)，允许使用、修改、分发和商用。分发软件副本或其重要部分时，请保留原版权声明和许可声明。引入的代码、地图数据和工具分别适用各自的许可，详见[第三方声明](THIRD_PARTY_NOTICES.md)。

- 感谢 [OpenTracks](https://github.com/OpenTracksApp/OpenTracks) 提供了 Android 长时间轨迹记录、服务生命周期和 GPX 处理方面的参考。
- 感谢 [Route Map Studio](https://github.com/manwithshit/route-map-studio) 的地图影片创意和开源实现。本项目从中适配了 12 套主题，参考了镜头和分镜设计，保留[原 MIT 许可](licenses/route-map-studio.txt)。
- 感谢 [OpenFreeMap](https://openfreemap.org/)、[OpenMapTiles](https://openmaptiles.org/)、[OpenStreetMap 贡献者](https://www.openstreetmap.org/copyright)与 [Mapzen](https://registry.opendata.aws/terrain-tiles/) 提供地图和高程数据。
