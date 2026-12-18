# Fluvetro 经典原生插件

适用于经典 uni-app 的 App 端 nvue 页面。将完整的 `Sandrox-Fluvetro` 目录放入 `nativeplugins`，在 manifest 中选择本地插件，重新构建自定义基座或离线应用。请勿同时安装 UTS 版。

在页面中使用 `fluvetro-view`，传入序列化后的 `configuration`，通过 `glassevent` 接收点击和选中变化。Android 在独立的背景容器内放置 `fluvetro-source`，控件与该容器同级。iOS 使用 UIKit 提供的背景。

插件的真机 arm64 框架最低支持 iOS 13。应用最低版本还受宿主运行时约束，经典离线 SDK 5.26 中的 `DCloudUTSExtAPI.framework` 要求 iOS 15。

参阅 [nvue 示例](https://github.com/sandroxy/fluvetro/blob/main/uni/examples/GlassPage.nvue) 和 [平台要求与配置](https://github.com/sandroxy/fluvetro/blob/main/doc/frameworks.md)。
