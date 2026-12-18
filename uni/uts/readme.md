# Fluvetro 经典 uni-app 液态玻璃组件

用于经典 uni-app 的 App 端 nvue 页面，支持按压反馈、选择预览和可配置的松手行为。使用 HBuilderX 5.26、Vue 3 和 UTS 兼容模式。将 `Sandrox-FluvetroClassic` 放入 `uni_modules`，重新构建包含原生组件的基座或应用。同一应用只安装一种模式。

```vue
<fluvetro-view class="choices" :configuration="choices" @glassevent="handle" />
```

`choices` 为 JSON 字符串。Android 在独立背景容器中使用 `fluvetro-source` 注册背景名，控件与容器同级。iOS 使用 UIKit 提供的背景。普通 app-vue 页面中的 WebView 内容无法实时折射。

Android 最低 API 23，硬件增强需要 API 33 及以上。插件的真机 arm64 框架最低支持 iOS 13，iOS 26 起使用系统液态玻璃。应用最低版本还受宿主运行时约束，经典离线 SDK 5.26 中的 `DCloudUTSExtAPI.framework` 要求 iOS 15。

参阅 [完整 nvue 示例](https://github.com/sandroxy/fluvetro/blob/main/uni/examples/GlassPage.nvue) 和 [组件注册、参数、事件与回退](https://github.com/sandroxy/fluvetro/blob/main/doc/frameworks.md)。
