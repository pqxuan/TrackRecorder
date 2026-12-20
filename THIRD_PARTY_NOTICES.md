# 第三方代码、素材和数据

[MIT 许可证](LICENSE) 适用于 TrackRecorder 的原创部分。下列内容保留各自的版权声明和许可。分发源码或打包应用时，请一并保留适用的声明。

## 随仓库提供的内容

| 内容 | 来源与适用许可 |
| --- | --- |
| 地图影片主题 | [Route Map Studio 的主题定义](https://github.com/manwithshit/route-map-studio/blob/4f5108cde1884ebd806f625877025ee27e6b013a/src/video/themes.ts) 由 Route Map Studio contributors 于 2026 年发布。移植的配色和参数见 [studio-palettes.js](app/src/main/assets/studio-palettes.js)，附 [MIT 许可全文](licenses/route-map-studio.txt) |
| 矢量瓦片解析 | [mvt.js](app/src/main/assets/mvt.js) 打包了 `@mapbox/point-geometry`（ISC）、`@mapbox/vector-tile` 和 `pbf`（BSD-3-Clause）。完整版权声明及条款见 [vector-tile.txt](licenses/vector-tile.txt) 和应用内的 [NOTICE.txt](app/src/main/assets/NOTICE.txt) |
| Gradle Wrapper | [Gradle](https://gradle.org/) 提供的启动脚本与 Wrapper JAR，见 [Apache License 2.0](licenses/Apache-2.0.txt) 及 [Gradle NOTICE](licenses/gradle-NOTICE.txt) |

## 地图与地形

[主题封面](app/src/main/assets/theme-covers.js)与[预览图](media/themes.png)使用模拟路线。底图署名为 [OpenFreeMap](https://openfreemap.org/) © [OpenMapTiles](https://openmaptiles.org/) © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。地形图使用 [Terrain Tiles © Mapzen](https://registry.opendata.aws/terrain-tiles/)。发布带底图或地形的图片和影片时，请保留相应来源标注。

## 构建时获取的组件

构建插件和其他依赖的版本在 [根构建脚本](build.gradle) 和 [应用构建脚本](app/build.gradle) 中指定。
