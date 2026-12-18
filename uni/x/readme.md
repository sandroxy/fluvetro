# Fluvetro uni-app x 液态玻璃

用于 App 端的 Vapor 页面。通过 `native-view` 使用原生表面、按压反馈和水平选择器。使用 HBuilderX 5.26 和 Vue 3。将 `Sandrox-Fluvetro` 放入 `uni_modules`，重新构建基座或应用。同一应用只安装一种模式。

```uts
import { FluvetroView } from '@/uni_modules/Sandrox-Fluvetro'
```

在 `native-view` 的 `init` 事件里创建绑定。Android 还需为独立的背景容器设置 `:flatten="false"`，使用 `FluvetroSource` 注册。iOS 使用 UIKit 提供的背景。页面销毁时释放绑定。

Android 增强需要 API 33 及以上。iOS 26 起使用系统液态玻璃，低版本使用系统材质。分发包使用真机 arm64 框架。应用最低版本同时受宿主运行时约束。

参阅 [完整 uvue 示例](https://github.com/sandroxy/fluvetro/blob/main/uni/examples/GlassPage.uvue) 和 [绑定、事件和生命周期](https://github.com/sandroxy/fluvetro/blob/main/doc/frameworks.md)。
