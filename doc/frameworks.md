# 在 React Native 和 Uni 中使用 Fluvetro

[English](frameworks-EN.md)

Android 适配器共用原生 `fluvetro-controls`，iOS 适配器共用 [UIKit 控件](../native/ios/README.md)。
宿主传入配置并接收离散事件。材质、按压、选择预览与回弹由对应的原生实现处理。
从源码构建时，在仓库根目录执行 Gradle 命令，需要 JDK 17 和 Android SDK 36。
构建 iOS 工程还需要 macOS、Xcode 26 及以上版本和 CocoaPods。

## React Native

以下接入方式适用于 React Native 0.81、React 19 和 React Native Gradle 插件。
Android 工程的 `minSdk` 至少为 24。API 24 至 32 使用原生回退。
iOS 最低为 15.1。两端的 Fabric 和 Paper 使用相同的 JS 接口。

在应用目录执行 `npm install @sandrox/fluvetro@1.0.0`，并在 Android 依赖仓库启用
`mavenCentral()`。如使用发行附件 `fluvetro-react-native-<版本>.tgz`，核对同名 `.sha256` 后在应用中用包管理器安装该文件。
如果希望从源码打包，可在 Fluvetro 仓库根目录执行以下命令。

```sh
native/android/gradlew -p native/android prepareReactNative
npm pack ./native/android/build/react-native --ignore-scripts --pack-destination native/android/build
```

在应用中用包管理器安装生成的 `sandrox-fluvetro-*.tgz`。按 [Android 指南](../native/android/README.md#本地依赖)
把 `native/android/build/repository` 加入宿主依赖仓库。启用自动链接，重新构建 Android 应用。
npm 包包含 TypeScript、Codegen 声明和 Android 适配源码，Gradle 按包版本解析两个 AAR。
iOS 包内有 podspec、桥接代码和同一份 Swift 原生源码。启用自动链接，在宿主的 `ios` 目录执行
`pod install`，使用生成的 workspace 构建。不要再单独链接 Fluvetro Swift Package 或 XCFramework。
切换架构后重新安装 Pods 并重建应用。只更新 JS 包不能更换已安装的原生代码。

[React Native 示例](../react-native/example/GlassExample.tsx)把背景子树放进
`GlassBackdrop`，把 `GlassView` 放在它的兄弟位置。用 `options` 传对象，`onGlassEvent`
接收下表中的事件。示例演示了选择回写和随文字增高。
iOS 上 `GlassBackdrop` 只是布局容器，UIKit 直接使用控件后方的画面。
切换到不可见但仍挂载的页面时设置 `active: false`，返回时恢复。

## 经典 uni-app 与 uni-app x

经典 UTS 和 uni-app x 可从 [DCloud 插件市场](https://ext.dcloud.net.cn/plugin?name=Sandrox-Fluvetro)
导入同一模块，也可以从 [GitHub Releases](https://github.com/sandroxy/fluvetro/releases) 下载
`fluvetro-uniapp-1.0.0.zip`，解压到 `uni_modules/Sandrox-Fluvetro/`。
legacy 使用单独的 `fluvetro-uniapp-legacy-1.0.0.zip`，解压到 `nativeplugins/`。
每个包都包含两个 Android 库。同一应用只装一种模式，升级时替换完整目录，并重新构建基座或应用。

### 从源码构建 Uni 包

根据项目选择一个命令。

```sh
native/android/gradlew -p native/android prepareUniLegacy -PclassicSdk=/path/to/classic/android
native/android/gradlew -p native/android prepareUniUts
```

上面的命令只包含 Android。构建双端包时，在选定命令后追加 `-PiosSdk=iphoneos`。
`legacy` 还需追加 `-PclassicIosSdk=/path/to/classic/ios`，该目录应包含
`SDK/inc` 和 `SDK/Libs/DCUniBase.framework`。产物包含匹配当前 Xcode 的 arm64 动态框架。
交叉编译模拟器框架可改用 `-PiosSdk=iphonesimulator`。对应 5.26 离线 SDK，
经典模式默认构建 x86_64，Vapor 需再加 `-PiosSimulatorArch=arm64`。还需匹配宿主和运行时支持的架构。切换目的地后重新生成并替换插件。
将 `Fluvetro.framework` 嵌入应用并参与签名。插件的真机框架最低支持 iOS 13，Vapor 示例使用 iOS 15。
应用最低版本还取决于宿主和运行时。经典离线 SDK 5.26 的 `DCloudUTSExtAPI.framework` 以 iOS 15 为目标。
需要兼容 iOS 13 或 14 时，请先核实应用实际链接的每个框架支持相应版本。

输出目录位于 `native/android/build/uni/`。经典 UTS 和 uni-app x 共用
`uts/Sandrox-Fluvetro`，由编译器按项目类型选择入口。legacy 使用 `legacy/Sandrox-Fluvetro`。

### 页面接入

示例使用 HBuilderX 5.26、Vue 3 和对应平台的离线 SDK。可将页面复制到宿主的 `pages`，在 `pages.json` 注册不带后缀的路径。

| 模式 | 安装与页面入口 |
| --- | --- |
| `legacy` | `classicSdk` 指向包含 `SDK/libs/uniapp-v8-release.aar` 的目录。将插件目录放到 `nativeplugins/`，在清单中选择本地原生插件，使用 [nvue 页面](../uni/examples/GlassPage.nvue)。 |
| `uts` | 将插件目录放到 `uni_modules/`。保留默认 easycom 扫描，直接使用同一份 [nvue 页面](../uni/examples/GlassPage.nvue)。 |
| `x` | 将插件目录放到 `uni_modules/`。参考 [uvue 页面](../uni/examples/GlassPage.uvue)在 `native-view` 上绑定原生控件。 |

Android 上经典两种方式都将 `fluvetro-source` 作为单独背景容器的直接子项，确保该容器保留原生 View。
`fluvetro-view` 的 `configuration` 接收完整 JSON 字符串，`@glassevent` 从 `event.detail` 取值。
iOS 经典页面仅挂载 `fluvetro-view`，参照示例用平台条件排除 `fluvetro-source`。
普通 `app-vue` 页面无法用这条路径读取 WebView 的实时像素。

经典 UTS 的 easycom 组件会在首次加载时注册原生视图。关闭自动扫描的项目可以在页面中从
`@/uni_modules/Sandrox-Fluvetro/components/fluvetro-view/fluvetro-view.vue` 导入并注册
`fluvetro-view`，Android 的 `fluvetro-source` 同理。离线工程需要编入模块导出的 Kotlin
或 Swift 源文件和依赖，包括 iOS 的 `GlassNvueComponent.swift`。无需手动填写组件注册表。

uni-app x 在 [native-view 的 init](https://doc.dcloud.net.cn/uni-app-x/component/native-view.html)
中创建 `FluvetroView(event.detail.element, json)`，之后调用 `configure(json)`。
iOS 由插件调用 `bindIOSView`。用 `APP-ANDROID` 限定 `FluvetroSource` 的导入、创建和释放。
Android 在 `onReady` 拿到独立背景元素后创建 `FluvetroSource(element, name)`。
为背景保留独立的原生 View，示例使用 `:flatten="false"`。若此时
[`getAndroidView()`](https://doc.dcloud.net.cn/uni-app-x/api/dom/element.html) 仍为空，
插件会在窗口发生布局时重新检查该元素，成功后立即移除监听。无效名称和等待时缺失 Activity 会报错。
若元素始终没有原生 View，`source.isBound()` 返回 false，控件保持 `NOT_READY`。
成功绑定后仍需看控件的绘制状态。隐藏时调用 `setPresented(false)`，恢复时传 `true`。
替换或卸载前调用各自已创建对象的 `destroy()` 并丢弃引用，等待绑定时也要这样做。
示例面向 Vapor。若要让阴影和按压放大超出边界，给 `native-view` 和允许溢出的父容器设置
`overflow: visible`，避免在矩形边缘裁切。按示例从 `event.detail` 直接读取 `kind`、`index` 等字段。
在字节码渲染模式下，回调对象没有 `getString()` 等 UTS 方法。其他页面渲染器需要单独检查。

## 背景与布局

iOS 根据视图层级合成，玻璃应位于可见背景之上。两端的框架配置都校验 `source`、
`baseColor`、`priority` 和 `allowTextures` 的格式，只有 Android 使用它们管理取景。

Android 背景与控件必须在同一 Activity 窗口可见且相交。一个源可服务多个控件，源名称在窗口内唯一。
背景不能包含玻璃。源缺失或不相交时返回 `NOT_READY`，源重名、递归、受保护窗口或
不支持的内容会回退。拥有取景权限时可通过 `allowTextures` 允许背景中的硬件 TextureView。
这项设置不会让普通 WebView 或 SurfaceView 变成可录制的 View。
若宿主能直接管理独立表面，可在原生侧用 `new GlassSource(view, name, provider)`
注册受信任的 `BackdropSource`，页面通过该名称获取背景。这时由提供者管理背景底色、内容许可和刷新。
例如 `SurfaceBackdrop` 由宿主通知稳定帧。移除控件和注册后，宿主还需关闭提供者。
限制见[材质契约](materials.md#background-ownership)。

同一来源且底色和纹理权限相同的控件共享图层检查，列表长度不再决定可用性。
长列表仍应考虑虚拟列表，滚动时检查内容和阴影是否完整。

普通 View 的重绘、滚动和相对位置变化在原生帧上处理。如果自绘背景更新后没有使 View 失效，
可在实际变化时递增 RN 背景或经典来源的 `revision`，或调用 x 的 `source.refresh()`。
不要逐帧从 JS 传位置或图片。

给控件明确的宽高。控件自行管理内容内边距，额外间距放在外层，字号变化时按
`layout` 事件调整高度。父容器为放大和阴影留出空间，保留正确的滚动裁剪。布局边缘取整、
裁剪和实际背景像素都会影响对照结果。控件负责绘制内容与背景，避免在控件上叠加框架背景、
边框、缩放、额外点击层或手势动画。

### 自定义内容

省略 `items` 和 `label` 可得到没有原生点击行为的玻璃。RN 使用 `GlassSurface` 包裹图片、
文字或按钮。传入与 `GlassView` 相同的基础配置和回调，外层 View 的布局决定材质尺寸。

```tsx
<GlassSurface options={{...base, radius: 18, bodyTint: '#8FF5F6FA'}}
  style={{width: 264, height: 92, padding: 20}} onGlassEvent={handle}>
  <Pressable onPress={open}><Text>Open</Text></Pressable>
</GlassSurface>
```

Uni 在同一个定位容器中先放普通玻璃，再放同位置、同尺寸的内容层。nvue 使用
`fluvetro-view`，uvue 使用 `native-view`。内容作为兄弟节点保留在框架中，不放进原生控件。
由宿主为这些子项管理焦点、点击、禁用和裁剪。为选择器或原生按钮保留原生触摸区域。

## 配置

每次传完整配置。布尔值使用 JSON 布尔类型，颜色使用 `#RRGGBB` 或 `#AARRGGBB`。
未知选项和无效更新会触发 `error`，保留上一份有效配置。Uni 传空字符串可撤下控件内容。

| 字段 | 含义 |
| --- | --- |
| `bodyTint` | 可选，覆盖材质表层的颜色和透明度。省略时按有效外观使用默认值。回退时使用 `fallbackColor`。 |
| `priority` | `low`、`normal`（默认）、`high`。额度紧张时优先保障按住的控件，再按优先级分配。 |
| `allowTextures` | 默认 false。仅在允许录制未受保护的硬件 TextureView 时开启。 |
| `source` | 必填，长度 1 至 128，仅英文字母、数字、点、下划线和短横线。 |
| `dark`、`baseColor`、`fallbackColor` | 必填，分别为当前有效外观是否为深色、透明背景后的底色、普通绘制的回退色。 |
| `color`、`selectedColor` | 必填，分别为普通内容和选中内容的颜色。 |
| `radius`、`textSize` | 圆角 0 至 4096 dp，默认取短边一半。字号 1 至 256 sp，默认 14。iOS 两者均用点，文字跟随动态字体。 |
| `enabled`、`active` | 默认均为 true。分别表示允许操作和页面处于活动状态。关闭任一项都会停用增强与输入。页面显隐由宿主控制。 |
| `label`、`clickable` | 省略标签得到空表面。有标签时默认可点击，传 false 仅显示内容。 |
| `items`、`selected` | 2 至 32 项和从 0 开始的有效选中下标。与 `label`、`clickable` 互斥。 |
| `allowVerticalScroll` | 仅用于选择器，默认 false。放入纵向滚动父容器时设为 true。 |
| `dragReleasePolicy` | 仅用于选择器。可选 `preview`（默认）、`inside`、`hitItem`，区分大小写。 |

标签可以是非空字符串或 `{"text":"Open","enabled":true,"icon":"ic_open"}`。文字最多
1024 个 UTF-16 单元。可选图标使用应用自有、具有固有尺寸的 Android drawable 名称。
开启资源压缩时用 `tools:keep` 保留动态引用的资源。整份配置最多 32768 个 UTF-16 单元。
将某一项的 `enabled` 设为 false 可禁用该项。iOS 图标使用宿主图片资源名或 `system:star.fill` 这样的系统符号名。按平台选择可用的名称。
Android 文字和图标按主题的
`disabledAlpha` 降低不透明度，缺省时使用原值的 50%。选择器的其他项仍可操作。

### 拖动松手

在 RN 的 `options` 或 Uni 的配置对象中，将 `dragReleasePolicy` 与 `items`、`selected` 放在同一层。

- `preview` 按透镜的逻辑预览目标提交，即使在控件外松手。
- `inside` 只在控件原始矩形内提交预览目标，包含四周的 4 dp（iOS 为 4 pt）内边距。适合需要拖出取消的导航栏。
- `hitItem` 按松手点所在的原生选项提交。在内边距、栏外或禁用项上松手会取消。

从选项边缘开始短拖，手指可能先于透镜跨到下一项。三种策略只在松手时判断，拖出再返回仍可继续选择。
目标不可用、系统取消手势或拖动中切换策略时保留原项，不发送 `change`。
策略只作用于原生横向拖动，不改变普通点击、无障碍操作或纵向滚动让路。

## 事件与回退

事件包含 `kind`、`index`、`status`、`message` 和 `height`。普通表面下标为 -1。

- `press` 来自原生按钮的点击。选择器在提交到不同项时发送一次 `change`。
  原生先更新，页面应将 `index` 写回下一份配置。预览和取消不会提交。
- `layout` 通过 `height` 报告最小内容高度，Android 单位为 dp，iOS 单位为点。宿主应换算为页面布局单位并给足高度。
  等宽槽位容纳不下时，选择器改用纵向原生布局并报告 `UNSUPPORTED`。示例中的固定尺寸仅适合示例文字。
- `error` 用 `INVALID_CONFIGURATION` 和 `message` 说明配置问题。iOS 选择器前景渲染失败时会报告
  `FAILED` 和具体原因，恢复原生按钮并保留选择操作。
- `status` 通知绘制状态变化。`RENDERED` 表示正在使用增强效果。其他结果包括
  `NOT_READY`、`DISABLED`、`UNSUPPORTED`、`BUDGET_EXCEEDED`、`POLICY_RESTRICTED` 和 `FAILED`。
  清空仍挂载的控件后，状态变为 `NOT_READY`，下标为 -1。异步通知只报告最新的状态变化。
  重复清空不会重复通知，卸载会取消待发通知。

iOS 26 及以上由 UIKit 提供液态玻璃。`RENDERED` 表示非空表面已挂载系统效果，无法据此确认 GPU 帧完成。
横向选择器通过 Metal 折射内层面板的边界、图标和文字。给镜片和阴影留出扩展空间，避免父容器裁剪。
启用减弱动态效果时关闭这层预览。
低版本显示系统材质并报告 `UNSUPPORTED`。启用降低透明度时使用回退色并报告 `POLICY_RESTRICTED`。

Android 增强绘制要求 API 33 及以上和硬件加速。不可用时保留原生内容和可用的点击操作。
同一窗口根下的框架控件共享预算和失败锁。临时策略解除后可恢复，
失败锁不会因重挂控件而清除。不要循环重建控件重试。
