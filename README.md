# Fluvetro

[English](README-EN.md)

Fluvetro 为 Android 和 iOS 提供原生液态玻璃表面、按压反馈与选择预览。
Android 使用独立渲染内核，iOS 使用 UIKit 系统材质。
应用负责内容、有效外观、操作和导航。

## 能力与边界

- 普通表面无需选中项，可用于胶囊、圆形和统一圆角的矩形；选择绑定使用水平等宽原生子控件。
- 横向选择器默认在松手时提交透镜的预览目标。宿主也可以要求在栏内松手，或按手指实际命中的选项提交。
- Android 使用同一光学内核、默认合成规则和弹簧参数，不按按钮、分段或其他组件类别切换配方。
- Android 背景来源显式提供；多个表面独立订阅，共享指定会话的资源预算与失败范围。
- 原生 View 保留布局、点击、焦点、禁用状态和无障碍语义；绘制放大不扩大点击区域。
- 不满足条件时保留调用方的原生绘制，状态区分未启用、不支持、预算不足、临时策略限制和失败。

原生库和 Uni 适配器最低支持 Android API 23，React Native 适配器最低支持 API 24。
宿主框架有更高要求时以宿主为准。增强效果需要 API 33 及以上、硬件加速和有效背景来源。
`ViewBackdrop` 支持同一窗口内的普通 View，也可显式允许硬件 TextureView。排除条件、几何与资源边界见
[材质契约](doc/materials.md)。由宿主管理的独立 SurfaceView 支持显式发布稳定帧和局部异步取景。

原生入口为 Android View 和 iOS UIKit。双端都支持 React Native、经典 uni-app 的 legacy 与 UTS 原生组件，
以及 uni-app x 的 `native-view`。经典 UTS 和 uni-app x 共用 `Sandrox-Fluvetro` 模块。
经典组件用于 `app-nvue` 页面。普通 `app-vue` 页面的
WebView 内容无法用当前取景方式实时折射。暂无 Flutter 适配器。

iOS 原生支持 iOS 13 及以上，iOS 26 及以上使用系统液态玻璃，低版本使用系统材质。
在系统液态玻璃上拖动横向选择器时，Fluvetro 通过 Metal 折射内层面板的边界、图标和文字。镜片边缘可透出背景并呈现色散。
打开“减弱动态效果”会关闭这层预览。
降低透明度时使用回退颜色。两端默认衬色一致，折射和光影随平台、背景及系统偏好而变化。

## 接入

| 平台 | 1.0.0 安装方式 | 指南 |
| --- | --- | --- |
| Android | [Maven Central](https://central.sonatype.com/artifact/io.github.sandroxy/fluvetro) · `io.github.sandroxy:fluvetro:1.0.0` | [原生 View](native/android/README.md) |
| iOS | 在 Swift Package Manager 中添加 `https://github.com/sandroxy/fluvetro.git`，选择版本 `1.0.0`。如发行页附有 XCFramework，也可选用该静态库 | [UIKit](native/ios/README.md) |
| React Native | [npm](https://www.npmjs.com/package/@sandrox/fluvetro) · `npm install @sandrox/fluvetro@1.0.0` | [Fabric 与 Paper](doc/frameworks.md#react-native) |
| 经典 uni-app UTS 与 uni-app x | 从 [DCloud 插件市场](https://ext.dcloud.net.cn/plugin?name=Sandrox-Fluvetro) 导入 `Sandrox-Fluvetro` | [nvue 与 Vapor](doc/frameworks.md#经典-uni-app-与-uni-app-x) |
| 经典 uni-app legacy | 从 [GitHub Releases](https://github.com/sandroxy/fluvetro/releases) 下载 `fluvetro-uniapp-legacy-1.0.0.zip` | [原生插件](doc/frameworks.md#经典-uni-app-与-uni-app-x) |

Android 新建表面可直接使用 `GlassLayout`，已有控件可使用 `GlassSurface`，选择容器可使用
`GlassSelection`。相关表面复用一个 `GlassSession`，页面暂时隐藏时保留该会话，最终销毁时关闭。
在目标应用中验收画面、手感和性能。

- [材质契约](doc/materials.md)：默认规则、背景能力、操作语义、资源与失败范围。
- [开发与检查](DEVELOPMENT.md)介绍工程入口和测试范围。
- [版本记录](CHANGELOG.md)和[制品准备](RELEASING.md)供升级和发布时查阅。
- [第三方来源与许可](THIRD_PARTY_NOTICES.md)。

原始代码采用 [Apache-2.0](LICENSE)，受控移植的来源与修改说明随 AAR 分发。
