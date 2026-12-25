# Fluvetro 液态玻璃

让列表从半透明的底栏下滚过，或在图片上放一个能透出背景的悬浮按钮。按下按钮时，玻璃随手指轻微放大，高光跟随触点移动，松开后回弹。

做底部导航或分段选择时，按住已选项左右拖动。透镜经过文字和图标时，覆盖的部分会放大、变色，在边缘弯折。用户可以先预览，再松手选中。页面切换、业务操作和主题由应用控制。

- **玻璃容器**可以承载自定义文字、图片和操作区，形状可选胶囊、圆形或圆角矩形。
- **按钮**可组合文字和本地图标，支持禁用和点击反馈。
- **选择器**支持点击、横向拖动和拖出取消，可与纵向滚动内容一起使用。
- **外观**提供浅色和深色默认衬色，可以单独调整衬色的颜色与透明度、圆角、字号及选中颜色。

## 兼容范围

| 工程 | 页面与接入方式 | Android | iOS |
| --- | --- | --- | --- |
| 经典 uni-app | Vue 3，nvue 页面，easycom 组件 | API 23 起 | iOS 15 起，arm64 真机 |
| uni-app x | Vapor，uvue 页面，`native-view` | API 23 起 | iOS 15 起，arm64 真机 |

两种工程共用一个 `Sandrox-Fluvetro` 模块。使用 HBuilderX 5.26 和匹配的运行环境。市场包按两种宿主的要求声明最低 iOS 15。内置框架的编译目标为 iOS 13，实际应用仍须满足宿主和 SDK 的更高要求。

Android 13（API 33）起，在硬件加速开启且背景可用时显示实时折射。更低版本仍能显示原生内容并响应点击。iOS 26 起使用系统液态玻璃，较早版本使用系统材质。开启“降低透明度”后改用回退色，开启“减弱动态效果”后不显示动态折射预览。

经典 App Vue 页面的 WebView 内容无法实时折射。请在 App 真机上验证。H5、小程序和 HarmonyOS 不在本插件的支持范围内。

## 安装

1. 从插件市场导入到目标工程，或从 [GitHub Releases](https://github.com/sandroxy/fluvetro/releases) 下载 `fluvetro-uniapp-<版本>.zip`，解压到 `uni_modules/Sandrox-Fluvetro/`。确认 `package.json` 直接位于这个目录下。
2. 经典工程保留默认 easycom 扫描。x 工程使用下方的 Vapor 示例。若项目使用 `nativeplugins` 中的 legacy 版，请先移除旧版及清单中的注册。两种插件不能同时安装。
3. 重新构建包含插件的自定义基座或应用。更新插件时替换完整模块并重新构建。只刷新页面无法加载新增的原生代码。

## 经典 uni-app 示例

把下面的页面保存为 `pages/glass/index.nvue`，在 `pages.json` 的 `pages` 中注册 `{"path":"pages/glass/index"}`。点击 Action 改变背景条纹颜色，点击或横拖切换选项。示例在隐藏页面时暂停控件，返回时恢复。

```vue
<template>
  <view class="page">
    <view class="scene">
      <view class="stripe" :style="{backgroundColor: accent}"></view>
      <fluvetro-source v-if="android" source="scene" class="marker" />
    </view>
    <fluvetro-view class="action" :configuration="action" @glassevent="handle" />
    <fluvetro-view class="choices" :configuration="choices" @glassevent="handle" />
  </view>
</template>
<script>
const input = {
  source: 'scene', priority: 'high', baseColor: '#FFFFFF', dark: false,
  color: '#102040', selectedColor: '#005BCD', fallbackColor: '#DDDDDD'
}
export default {
  data() { return { android: uni.getSystemInfoSync().platform === 'android', index: 0, active: true, accent: '#D05F69' } },
  computed: {
    action() { return JSON.stringify({...input, label: 'Action', active: this.active}) },
    choices() {
      return JSON.stringify({...input, items: ['One', 'Two', 'Three'], selected: this.index, active: this.active})
    }
  },
  onShow() { this.active = true },
  onHide() { this.active = false },
  methods: {
    handle(event) {
      const detail = event.detail
      if (detail.kind === 'press') this.accent = this.accent === '#35B965' ? '#D05F69' : '#35B965'
      if (detail.kind === 'change') this.index = detail.index
      if (detail.kind === 'status') console.log(detail.status)
      if (detail.kind === 'error') console.error(detail.message)
    }
  }
}
</script>
<style>
.page { flex: 1; }
.scene { position: absolute; top: 0; left: 0; right: 0; bottom: 0; background-color: #83A9D3; }
.stripe { width: 140rpx; height: 900rpx; margin-left: 120rpx; }
.marker { position: absolute; top: 0; left: 0; width: 2rpx; height: 2rpx; }
.action { width: 320rpx; height: 108rpx; margin-left: 56rpx; margin-top: 160rpx; }
.choices { width: 600rpx; height: 112rpx; margin-left: 56rpx; margin-top: 112rpx; }
</style>
```

Android 上，`fluvetro-source` 必须是背景容器的直接子节点。上例中的 `scene` 是整个背景，`marker` 只负责标记它。把玻璃放在背景容器外面，两者在屏幕上重叠。iOS 无需标记，UIKit 使用控件背后的画面。

`configuration` 接收整个配置序列化后的 JSON 字符串。监听 `glassevent`，从 `event.detail` 读取事件。收到 `change` 时更新页面里的选中下标，否则下次发送配置时会恢复旧值。

关闭 easycom 自动扫描时，从 `@/uni_modules/Sandrox-Fluvetro/components/fluvetro-view/fluvetro-view.vue` 导入并注册组件。Android 还需按相同目录结构注册 `fluvetro-source`。

## uni-app x 示例

将以下页面保存为 `pages/glass/index.uvue`，同样在 `pages.json` 注册。切换选项时，背景条纹跟着变色。示例在 `init` 时创建控件，切换后用 `configure` 更新配置，页面卸载时释放实例。

```vue
<template>
  <view class="page">
    <view id="scene" :flatten="false" class="scene">
      <view class="stripe" :style="{ backgroundColor: accent }" />
    </view>
    <native-view class="choices" @init="init" @glassevent="handle" />
  </view>
</template>
<script setup lang="uts">
import { FluvetroView } from '@/uni_modules/Sandrox-Fluvetro'
// #ifdef APP-ANDROID
import { FluvetroSource } from '@/uni_modules/Sandrox-Fluvetro'
// #endif

const accent = ref('#D05F69')
// #ifdef APP-ANDROID
let source: FluvetroSource | null = null
// #endif
let glass: FluvetroView | null = null
let index = 0
function options(): string {
  const props: UTSJSONObject = {
    source: 'scene', priority: 'high', baseColor: '#FFFFFF', dark: false, color: '#102040',
    selectedColor: '#005BCD', fallbackColor: '#DDDDDD',
    items: ['One', 'Two', 'Three'], selected: index
  }
  return JSON.stringify(props)!
}
function init(event: UniNativeViewInitEvent) {
  glass?.destroy()
  glass = new FluvetroView(event.detail.element, options())
}
type GlassDetail = { kind: string, status: string, message: string, index: number, height: number }
function handle(event: UniNativeViewEvent) {
  const detail = event.detail as GlassDetail
  if (detail.kind == 'change') {
    index = detail.index
    accent.value = accent.value == '#35B965' ? '#D05F69' : '#35B965'
    glass?.configure(options())
  }
  if (detail.kind == 'status') console.log(detail.status)
  if (detail.kind == 'error') console.error(detail.message)
}
// #ifdef APP-ANDROID
onReady(() => {
  const scene = uni.getElementById('scene')
  if (scene == null) throw new Error('Missing scene element')
  source = new FluvetroSource(scene, 'scene')
})
// #endif
onShow(() => glass?.setPresented(true))
onHide(() => glass?.setPresented(false))
onUnload(() => {
  glass?.destroy()
  // #ifdef APP-ANDROID
  source?.destroy()
  // #endif
})
</script>
<style>
.page { flex: 1; }
.scene { position: absolute; top: 0; left: 0; right: 0; bottom: 0; background-color: #83A9D3; }
.stripe { width: 70px; height: 450px; margin-left: 60px; }
.choices { overflow: visible; width: 300px; height: 56px; margin-left: 28px; margin-top: 190px; }
</style>
```

- Android 需要独立的背景视图，保留 `:flatten="false"`。只在 `APP-ANDROID` 分支导入、创建和释放 `FluvetroSource`。`source.isBound()` 表示已找到背景视图，实际绘制结果看控件的 `status`。
- iOS 由插件绑定 UIKit 视图。两端都从 `event.detail` 直接读取字段。在字节码渲染模式下，事件对象没有 `getString()` 等 UTS 方法。
- 保留但不可见的页面调用 `setPresented(false)`，返回时传 `true`。替换或卸载控件前调用 `destroy()`，背景仍在等待绑定时也要释放。需要显示完整阴影时，检查 `native-view` 和父容器的 `overflow` 设置。

## 配置玻璃

每次更新都发送完整配置。两端都要填写下列六个字段，即使 iOS 不需要注册背景。布尔值用 `true` 或 `false`，颜色用 `#RRGGBB` 或 `#AARRGGBB`，透明度在最前面。

| 必填字段 | 用途 |
| --- | --- |
| `source` | 背景名，如 `scene`。限 1 到 128 个英文字母、数字、点、下划线或短横线。Android 上要与注册名一致。 |
| `dark` | 页面当前是否为深色。应用切换主题时一起更新颜色和这个值。 |
| `baseColor` | Android 上背景透明部分后方的底色。 |
| `fallbackColor` | 无法显示增强效果时的背景色。选用不透明且与文字对比清楚的颜色。 |
| `color`、`selectedColor` | 普通内容和选中内容的颜色。 |

### 容器、按钮和选择器

在上面的基础配置上选择一种用法。

- **自定义容器**。省略 `label` 和 `items`。在同一定位容器中先放玻璃，再放位置和大小相同的内容层。两层为兄弟节点，点击、焦点和裁剪由内容层处理。
- **按钮**。添加 `"label":"收藏"`。点击产生 `press`。只想显示标签时加上 `"clickable":false`。
- **选择器**。添加 `"items":["最近","收藏"],"selected":0`。支持 2 到 32 项，下标从 0 开始，不同时传 `label` 或 `clickable`。在纵向滚动区域内可设置 `allowVerticalScroll: true`，让纵向手势交给外层处理。

标签和每个选项都可以用非空字符串或对象，例如 `{"text":"收藏","icon":"ic_star","enabled":true}`。Android 的图标用应用内有固有尺寸的 drawable 资源名，启用资源压缩时用 `tools:keep` 保留动态引用的图标。iOS 使用应用图片名或 `system:star.fill` 这样的系统符号名。按平台传入对应名称。单项设置 `enabled: false` 可禁用该项。

### 松手时选中哪一项

将 `dragReleasePolicy` 和 `items` 放在同一层。从选项边缘开始短拖时，手指可能已进入下一项，透镜还在预览原项。这时三种行为的区别最明显。

| 值 | 松手结果 |
| --- | --- |
| `preview`（默认） | 选中透镜预览的选项，即使手指已离开控件。 |
| `inside` | 在控件内松手就选中预览项，拖出后松手则取消。适合底部导航。 |
| `hitItem` | 选中手指下的选项。在内边距、禁用项或控件外松手会取消。 |

`inside` 的范围按原始控件计算，包含四周的 4 dp（iOS 为 4 pt）内边距。按压放大不会扩大点击区域。拖出再返回仍可继续选择。预览期间、取消时以及选中项没有改变时，都不会发出 `change`。

### 外观与状态

| 字段 | 默认值与用法 |
| --- | --- |
| `bodyTint` | 默认在背景上叠加 40% 不透明度的浅色或深色衬色。深色底栏后的背景过亮时，可试用 `#BA121212`。它只加深衬色。省略该字段可恢复默认值。 |
| `radius` | 默认取短边的一半。宽高相同时为圆形。可设 0 到 4096，Android 用 dp，iOS 用 pt。 |
| `textSize` | 默认 14，范围 1 到 256。Android 用 sp，iOS 用 pt，文字随系统字号调整。 |
| `enabled`、`active` | 默认均为 `true`。前者控制是否可操作，后者表示页面是否处于活动状态。任意一项关闭时暂停增强效果和输入。 |
| `priority` | Android 资源紧张时优先显示按住的控件，其余按 `high`、`normal`（默认）、`low` 分配。 |
| `allowTextures` | 默认 `false`。仅当你有权采样未受保护的硬件 TextureView 时开启。 |

## 处理事件与回退

| `kind` | 页面如何处理 |
| --- | --- |
| `press` | 执行按钮操作。普通表面的 `index` 为 -1。 |
| `change` | 原生控件已切换选项。用 `index` 更新页面状态，再执行导航或筛选。 |
| `layout` | `height` 是内容所需的最小高度，Android 用 dp，iOS 用 pt。换算为页面布局单位后给足空间。 |
| `status` | `status` 表示当前绘制状态。`RENDERED` 表示已使用增强效果。其他状态见下表。 |
| `error` | 读取 `status` 和 `message`。配置错误会保留上一份有效配置。传入空字符串可清空控件。 |

示例尺寸适合示例文字。大字号或长标题放不进等宽槽位时，控件会改用纵向原生布局并报告 `UNSUPPORTED`。为放大和阴影留出空间，避免在按钮或选择器上叠加点击层。

### 为什么没有看到玻璃效果

| 状态 | 排查建议 |
| --- | --- |
| `NOT_READY` | 检查控件是否挂载、宽高是否有效。Android 再检查背景名、是否同窗口可见且有重叠。 |
| `UNSUPPORTED` | 检查系统版本、硬件加速、背景类型和选项宽度。早期 iOS 会显示系统材质。 |
| `DISABLED` | 核对页面显隐、`active` 和禁用状态。 |
| `POLICY_RESTRICTED` | 检查省电、温度、系统动画与辅助功能设置，限制解除后再观察。 |
| `BUDGET_EXCEEDED` | Android 当前可用资源不足。优先保留重要控件，缩小不必要的取景范围。 |
| `INVALID_CONFIGURATION` | 检查必填字段、类型、下标及图标名。单个标签不超过 1024 个 UTF-16 代码单元，完整配置不超过 32768 个。 |
| `FAILED` | 保留诊断信息和原生操作。Android 上反复重建控件不会清除同一窗口的渲染故障。iOS 透镜绘制失败时仍可使用原生选项。 |

### 多个控件和动态背景

Android 上同一窗口中一个背景名只注册一次，可供多个控件使用。背景容器不能包含玻璃自身。优先让原生视图正常重绘，避免逐帧从 JS 发送位置或截图。自绘内容变了但原生视图没有发起重绘时，经典模式更新背景标记的 `revision`，x 调用 `source.refresh()`。多个控件仍需分别绘制，建议在目标设备上连续滚动、缩放，观察画面和操作是否流畅。

`allowTextures` 不适用于 WebView、SurfaceView 或受保护的窗口。插件无需额外权限，不包含广告。指定的背景和控件内容在设备上处理，插件不会上传或持久保存画面。

## 源码与许可

[Fluvetro](https://github.com/sandroxy/fluvetro) 的原创代码采用 Apache-2.0 许可。分发时请保留包内的 `LICENSE`、`NOTICE` 和 `THIRD_PARTY_NOTICES.md`。在[发行页](https://github.com/sandroxy/fluvetro/releases)选择与安装版本一致的标签，可查阅该版本的源码、示例和第三方来源。
