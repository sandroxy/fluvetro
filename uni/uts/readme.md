# Fluvetro 液态玻璃

通过同一个 `Sandrox-Fluvetro` 模块在经典 uni-app 的 nvue 页面和 uni-app x 的 Vapor 页面使用原生玻璃表面与选择器。支持按压反馈、拖动预览和可配置的松手行为。

使用 HBuilderX 5.26 和 Vue 3。把模块放入 `uni_modules`，重新构建包含原生组件的基座或应用。请勿同时安装 legacy 原生插件。

## 经典 uni-app

保留默认 easycom 扫描，在 nvue 页面使用组件。组件自行注册，`choices` 为完整的 JSON 字符串。

```vue
<fluvetro-view class="choices" :configuration="choices" @glassevent="handle" />
```

Android 在独立背景容器内用 `fluvetro-source` 注册背景名，玻璃控件与容器同级。iOS 使用 UIKit 提供的背景。普通 app-vue 页面中的 WebView 内容无法实时折射。参阅 [完整 nvue 示例](https://github.com/sandroxy/fluvetro/blob/main/uni/examples/GlassPage.nvue)。

## uni-app x

```uts
import { FluvetroView } from '@/uni_modules/Sandrox-Fluvetro'
```

在 `native-view` 的 `init` 事件里创建绑定。Android 还需为独立的背景容器设置 `:flatten="false"` 并使用 `FluvetroSource` 注册。页面销毁时释放绑定。参阅 [完整 uvue 示例](https://github.com/sandroxy/fluvetro/blob/main/uni/examples/GlassPage.uvue)。

## 平台要求

Android 最低 API 23，硬件增强需要 API 33 及以上。分发包包含最低支持 iOS 13 的真机 arm64 框架。按 5.26 离线宿主的要求，示例应用以 iOS 15 为起点。iOS 26 起使用系统液态玻璃，低版本使用系统材质。

参阅 [接入、参数、事件与回退](https://github.com/sandroxy/fluvetro/blob/main/doc/frameworks.md)。
