# Fluvetro

[English](README-EN.md)

Fluvetro 为 Android 和 iOS 应用提供液态玻璃效果。你可以让滚动的内容透过悬浮按钮，也可以给底部导航栏加上一枚能拖动的透镜。

按住当前选项，透镜会随手指移动。经过两个选项之间时，透镜内的图标和文字会局部放大、变色，靠近边缘的部分随弧面弯折。拖动时可以先看清目标，松手后再切换页面。

## 选择适合界面的用法

- **卡片和浮层**。把文字、图片或已有控件放在玻璃上。用圆角矩形、胶囊或圆形适配布局，保留内容原有的点击和无障碍操作。
- **按钮**。按下时玻璃放大，高光随触点移动，松手后回弹。放大只影响画面，点击区域保持不变。
- **底栏和分段选择器**。点击选项或从当前选项开始横拖。默认松手时选中透镜预览的选项，即使手指已经离开底栏。也可以让用户拖出取消，或始终以松手时指向的选项为准。

应用决定显示什么、何时切换页面以及使用哪套主题。Fluvetro 提供浅色和深色的默认衬色，也可分别调整衬色及其透明度、文字和图标的颜色、圆角与字号。两个平台的光影会随背景和系统设置变化。

## 平台与安装

| 接入方式 | 从哪里开始 |
| --- | --- |
| [Android View](native/android/README.md) | 从 [Maven Central](https://central.sonatype.com/artifact/io.github.sandroxy/fluvetro) 引入 `io.github.sandroxy:fluvetro`。普通容器用 `GlassLayout`，已有控件用 `GlassSurface`，等宽选项用 `GlassSelection`。 |
| [iOS UIKit](native/ios/README.md) | 在 Swift Package Manager 中添加 `https://github.com/sandroxy/fluvetro.git`，或选用[发行附件](https://github.com/sandroxy/fluvetro/releases)中的静态 XCFramework。 |
| [React Native](doc/frameworks.md#react-native) | 执行 `npm install @sandrox/fluvetro`。Fabric 和 Paper 使用相同的 [JS 接口](react-native/README.md)。 |
| [经典 uni-app UTS 与 uni-app x](uni/uts/readme.md) | 从[发行附件](https://github.com/sandroxy/fluvetro/releases)下载 Uni ZIP。Vue 3 nvue 和 x Vapor 共用 `Sandrox-Fluvetro` 模块。 |
| [经典 uni-app 原生插件](uni/legacy/readme.md) | nvue 项目可单独下载 legacy ZIP，安装到 `nativeplugins`。同一应用只选一种 Uni 接入方式。 |

[框架接入指南](doc/frameworks.md)列出了各端的系统要求、安装步骤、配置和事件。经典 uni-app 的普通 App Vue 页面无法通过该插件实时折射 WebView 内容。暂无 Flutter 适配器。

## 设备上能看到什么

**Android** 原生库和 Uni 支持 API 23 起，React Native 适配器支持 API 24 起。实时折射需要 Android 13（API 33）或更高版本、硬件加速和可用的背景。应用指定玻璃后方的视图，多个控件可以共用它。地图等动态纹理需要显式允许采样。条件不满足时，保留原生内容和可用操作。

**iOS** 原生库支持 iOS 13 起。iOS 26 及以上使用 UIKit 系统液态玻璃，拖动选择器时用 Metal 折射面板、图标和文字。早期系统显示系统材质。开启“减弱动态效果”会关闭动态折射预览，开启“降低透明度”会改用应用指定的回退色。框架和应用可能有更高的系统要求。

## 进一步了解

- [Android 材质与资源管理](doc/materials.md)介绍动态背景、默认光学参数、资源限制和回退原因。
- [版本记录](CHANGELOG.md) · [开发与测试](DEVELOPMENT.md) · [发布指南](RELEASING.md)

Fluvetro 的原创代码采用 [Apache-2.0](LICENSE) 许可。Android 光学程序、原生移植及相关修改见[第三方来源与许可](THIRD_PARTY_NOTICES.md)。
