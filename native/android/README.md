# Android 接入

[English](README-EN.md)

Fluvetro 使用原生 View，不依赖 Compose 或跨框架运行时。最低 API 23；增强绘制需要
API 33 及以上。所有接口、订阅和绘制在主线程调用。

直接绑定原生控件只需 `fluvetro`。React Native 和 Uni 通过可选的
`fluvetro-controls` 共用原生控件，安装与配置见[框架接入](../../doc/frameworks.md)。

## 本地依赖

1.0.0 发布到 Maven Central 后，在依赖仓库中启用 `mavenCentral()`，使用下方坐标即可。
发布前或从源码集成时，安装 JDK 17 与 Android SDK 36，配置 `ANDROID_HOME` 或本目录
被忽略的 `local.properties`，然后在仓库根目录执行：

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
```

输出目录为 `native/android/build/repository`。在消费工程的 Gradle 属性中明确提供
`fluvetroRepository`，值为该目录的绝对路径，并添加 Maven 仓库：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("fluvetroRepository").get()) } }
            filter {
                includeModule("io.github.sandroxy", "fluvetro")
                includeModule("io.github.sandroxy", "fluvetro-controls")
            }
        }
    }
}
```

在应用模块中添加依赖：

```kotlin
dependencies {
    implementation("io.github.sandroxy:fluvetro:1.0.0")
}
```

从源码构建时，版本以 [gradle.properties](gradle.properties) 为准。
再次生成同版本本地制品后，使用 `--refresh-dependencies` 更新消费者缓存。
也可以运行 `:fluvetro:assembleRelease`，将 `fluvetro/build/outputs/aar/fluvetro-release.aar`
作为本地文件依赖。AAR 没有外部运行时依赖，并包含消费者 R8 规则与许可材料。

## 普通表面

应用创建并持有一个 `GlassSession`，显式启用。相关表面共享这个会话。有效外观与颜色
由调用方提供，不从全局主题推断。下面的对象均在主线程创建：

```java
GlassSession session = new GlassSession(activity);
session.setEnabled(true);
ViewBackdrop backdrop = new ViewBackdrop(backgroundView, activity.getWindow(), backgroundColor);
GlassAppearance appearance = new GlassAppearance(dark, normalContentColor, selectedContentColor);
GlassLayout surface = new GlassLayout(activity, session, backdrop, appearance);
surface.setBackground(nativeFallbackDrawable);
surface.addView(nativeContentView);
surface.setOnClickListener(view -> runApplicationAction());
```

`backgroundView` 与玻璃表面应位于同一窗口的独立兄弟分支，来源中不能包含玻璃自身。
为表面设置实际布局尺寸，并为父容器保留视觉溢出的空间；不要扩大点击区域来容纳缩放。
内容变化后调用 `backdrop.invalidate()`，自定义 Canvas 内容也需要通知。多个控件可共享
同一个 `ViewBackdrop`，各自解除订阅不会相互覆盖。

若拥有背景纹理的显示与取景权限，可传入 `new ViewBackdrop(backgroundView, window, backgroundColor, true)`。
它直接录制硬件 TextureView，保留宿主监听器。普通构造器继续排除纹理。首帧时间戳为零、
纹理未就绪时使用原生绘制。请在目标地图或视频组件中检查连续更新、遮挡与恢复。
独立 SurfaceView、WebView 和受保护窗口不适用此路径。

持续变化的背景会触发每个可见表面的局部取景和光学合成。共享会话可以统一管理预算，
不会把多块玻璃的渲染成本降到一块。取景内容相同的控件可以共用一个 `ViewBackdrop`。
若底栏还应折射上层内容，请为它指定能正确覆盖这些内容的独立背景分支。
请在优化构建中分别检查滚动、缩放、交互和静止时的表现。

对于受你控制、已取得取景许可的独立 SurfaceView，可在 API 33 及以上使用
`new SurfaceBackdrop(surfaceView, window, backgroundColor)`。仅适用于能够明确通知画面变化的静止场景。
每次开始更新或移动前调用 `beginUpdate()`，稳定帧送入表面后调用 `frameAvailable()`。
创建、尺寸变化和恢复后也要发布新的稳定帧。异步等待时使用原生绘制。控件可共用来源，
每个控件只复制自己的局部区域。先关闭控件，最后关闭来源。持续视频和拖动中的实时折射请使用纹理路径。

`GlassLayout` 已转发材质生命周期，提供普通 FrameLayout 的原生内容布局。内容使用
`GlassAppearance.contentColor` 着色。彩色图片和角标可以通过 `surface.material().setPreserveContentColors(true)` 保留原色。
`GlassAppearance` 的可选第四个参数为 ARGB 衬色，控制折射背景与内容之间的颜色和透明度。
默认形状为胶囊；宽高相同得到圆形。
`surface.material().setCornerRadius(radiusPixels)` 设置统一圆角矩形，参数是实际像素。
更新外观时调用 `setAppearance`，并同步更新背景来源底色与原生回退绘制。

可编译的完整 Activity 示例见
[ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java)。
示例使用独立的普通表面，点击后更新其下方的原生背景。

## 已有原生控件与选择容器

`GlassSurface` 将材质绑定到已有 View；`Content.draw` 仅绘制原生文字、图标或内容，
不能再次调用绑定 View 的 `draw()`。在宿主的 `draw` 中先调用 `material.draw(canvas)`；
返回 `false` 时执行原来的 `super.draw(canvas)`。

`GlassSelection` 绑定至少两个水平等宽的原生子控件，容器四边内距为 4 dp。
传入每个子控件的原生内容绘制回调。点击处理仍归属原生子控件，其点击或选中回调中调用
`syncSelection(index)` 同步已提交状态。有效的拖动释放只触发一次原生 `performClick`。
未被宿主接受的预览会恢复。镜片回弹时，按住镜片或当前选中的原生子控件都能再次拖动。
`allowVerticalScroll` 只控制纵向滚动让路，不改变材质参数。

用 `selection.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE)` 可限制栏外松手。

| 策略 | 松手时的行为 |
| --- | --- |
| `PREVIEW`（默认） | 提交透镜的逻辑预览目标，在栏外松手也生效 |
| `INSIDE` | 在控件原始矩形内（含 4 dp 内边距）提交预览目标，在栏外取消 |
| `HIT_ITEM` | 提交松手点所在的原生子控件，在内边距或栏外取消 |

判断只发生在松手时。拖出再返回仍可提交。命中范围不随透镜放大。
目标不可用、手势被取消或拖动中改用另一策略都会恢复原选项，不触发点击。
普通点击和无障碍操作沿用原生行为。

选择绑定不决定原生文字布局。长文字或大字体需要纵向重排时，保留原生完整内容并使用
原生绘制。绑定会拒绝不符合水平等宽布局的增强绘制；不能为保留材质强制截断文字。

自定义绑定需要完整转发以下事件：

| 原生事件 | 材质调用 |
| --- | --- |
| attach / detach | `attached()` / `detach()` |
| layout | `geometryChangedByLayout()`，然后 `updateRegistration()` |
| 视图或窗口可见性变化 | `updateRegistration()` |
| 窗口焦点变化 | `focusChanged(focused)` |
| `onRtlPropertiesChanged` | `directionChanged()` |
| 开始 / 结束临时移出 | `startTemporaryDetach()` / `finishTemporaryDetach()` |
| 原生内容失效 | `inkChanged()` |
| 普通表面的 drawable state / hotspot | `stateChanged()` / `hotspotChanged(x, y)` |
| 选择容器的 intercept / touch | `intercept(event)` / `touch(event)` |

重复解析同一布局方向时，`directionChanged()` 会刷新文字和图标并保留当前手势。
布局方向翻转时会取消预览，保留已提交的选择。

页面被其他内容覆盖但仍处于 View 的可见树中时，宿主通过 `setMaterialVisible(false)`
暂停材质，恢复时设回 `true`。最终不再使用绑定时调用 `close()`；临时 detach 不等于最终关闭。
布局允许的额外绘制可通过 `setOverflow(ancestor, viewport)` 回放到指定祖先的 overlay。
回放范围受祖先和 viewport 的可见区域限制。按住、拖动与回弹时，回放覆盖缩放和位移后的
玻璃与外阴影。如果直接父容器裁剪子 View，指定该父容器还可以恢复静止时被裁掉的阴影。
该操作复用已有绘制记录，保持触摸范围和背景取景尺寸。

绑定会确保没有原生背景的 ViewGroup 也能进入自定义绘制，关闭绑定时恢复原来的
`willNotDraw`。暂停时会清除原生按压状态并调用 `jumpDrawablesToCurrentState()`。
若原生背景使用 `RippleDrawable`，可用 `new PressFeedback(nativeRipple)` 包装每个控件
各自的波纹；它保留调用方的颜色与几何，通过重建相同的原生 Drawable 清除尚未首次绘制的
延迟动画，防止页面恢复后重放旧按压。波纹内容与遮罩必须提供 `ConstantState`。
自定义反馈 Drawable 由调用方提供等价的停止与恢复行为。

## 状态与资源所有权

`status()` 说明当前结果，只有 `RENDERED` 表示增强绘制成功。`NOT_READY`、`UNSUPPORTED`、
`BUDGET_EXCEEDED`、`POLICY_RESTRICTED`、`DISABLED`、`FAILED` 与 `CLOSED` 分别保留其含义。
始终提供可用的原生背景、内容和操作；不要把原生回退标记为玻璃渲染成功。

暂时隐藏后继续使用同一会话，最终销毁逻辑所有者时调用 `session.close()`。
`setEnabled(false)` 释放增强资源；再次启用会重新评估条件，但不清除失败锁。
多个材质会按显示尺寸共享绘制预算。使用 `material.setPriority(RecordingBudget.Priority.HIGH)`
为重要操作争取空间。默认 `NORMAL`，辅助控件可选 `LOW`。正在按住的控件优先。
未分到预算的控件保留原生绘制，空间释放后会自动重新评估，无需重建。
不要为每个控件分别创建会话绕开总预算，也不要通过重建会话自动重试渲染失败。
确有独立生命周期的界面可以拥有独立会话。
失败原因可通过 `session.failure()` 和 `session.failureCause()` 查询；不会自动重试。

背景能力、默认光学规则、临时策略、资源上限与失败范围的完整定义见
[材质契约](../../doc/materials.md)。真实项目的外观、手感与资源消耗需要在目标设备验证。
