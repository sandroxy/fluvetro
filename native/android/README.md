# Android 接入

[English](README-EN.md)

在滚动内容上放一个会随按压回弹的按钮，或让透镜在一组选项之间滑动。Fluvetro 使用 Android 原生 View，无需 Compose。最低支持 API 23。实时折射需要 API 33 及以上、硬件加速和可见的背景，其他情况下控件使用应用提供的原生外观。在主线程创建、更新、绘制和关闭所有绑定。

| 需要做什么 | 选择哪个类 |
| --- | --- |
| 新增卡片或按钮 | `GlassLayout` 是一个 FrameLayout，已处理材质生命周期。 |
| 为已有控件增加玻璃效果 | `GlassSurface` 将材质绑定到现有 View。 |
| 为等宽选项增加可拖动透镜 | `GlassSelection` 绑定到一组原生子控件，仍通过子控件的点击处理选择。 |

## Maven Central

原生接入只需 `fluvetro`。React Native 和 Uni 另用 `fluvetro-controls` 提供框架所需的控件，详见[框架接入](../../doc/frameworks.md)。

在项目依赖仓库中启用 `mavenCentral()`，在应用模块中添加依赖。

```kotlin
dependencies {
    implementation("io.github.sandroxy:fluvetro:1.0.0")
}
```

## 创建第一个玻璃按钮

在 Activity 中先把背景和按钮放在同一窗口的两个独立分支。下面假设 `backgroundView` 已经加入布局，`backgroundColor` 是透明区域后面的底色。使用页面实际的明暗模式和前景色，准备一个普通按钮背景及原生内容。为相关控件创建一个共享的 `GlassSession` 并显式启用。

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
把 `surface` 加到背景上方，设置实际宽高，为放大和阴影留出空间。放大时点击范围保持不变。
内容变化后调用 `backdrop.invalidate()`，自定义 Canvas 内容也需要通知。多个控件可共享
同一个 `ViewBackdrop`，各自解除订阅不会相互覆盖。

完整的 [ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java) 演示了如何放置玻璃按钮和选择器。按钮改变背景图案的位置，选择器切换圆点和条纹。两个控件共用背景和会话，离开页面时暂停，返回时恢复。

### 动态背景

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

### 形状与颜色

`GlassLayout` 的子控件沿用 FrameLayout 的布局方式。内容使用
`GlassAppearance.contentColor` 着色。彩色图片和角标可以通过 `surface.material().setPreserveContentColors(true)` 保留原色。
`GlassAppearance` 的可选第四个参数为 ARGB 衬色，控制折射背景与内容之间的颜色和透明度。
未传衬色时，浅色模式用 `0x66FAFAFA`，深色模式用 `0x66121212`。默认形状为胶囊，宽高相同时为圆形。
`surface.material().setCornerRadius(radiusPixels)` 设置统一圆角矩形，参数是实际像素。
更新外观时调用 `setAppearance`，并同步更新背景来源底色与原生回退绘制。

## 为已有控件增加材质

用 `GlassSurface` 绑定已有 View。在这个 View 的 `draw` 中先调用 `material.draw(canvas)`，返回 `false` 时再执行原来的 `super.draw(canvas)`。`Content.draw` 回调只绘制文字、图标等前景内容。不要在回调中再次调用绑定 View 的 `draw()`，否则会递归绘制。

## 接入横向选择器

[ChoiceBar.java](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ChoiceBar.java) 是示例工程中的完整控件，可以和 [ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java) 一起阅读。它把两个原生按钮等宽排列，四周留出 4 dp。下面沿用上面的会话和背景，`showPattern` 代表应用自己的内容切换操作。创建后把 `bar` 添加到前景布局。

```java
ChoiceBar bar = new ChoiceBar(activity, session, backdrop, appearance, 1, index -> {
    // Update the content behind the glass when the user changes the selection.
    showPattern(index);
    backgroundView.invalidate();
    backdrop.invalidate();
});
```

1. 先添加至少两个等宽子控件，再创建 `GlassSelection`。传入子项数量和绘制回调。回调在子控件本地坐标中只画文字和图标。
2. 绑定后立即调用 `syncSelection(initialIndex)`，并同步按钮的选中状态和原生颜色。示例初始选中第二项，下标为 1。恢复页面状态时同样调用此方法，它不会触发点击。
3. 让子控件的原生点击处理程序更新应用状态并调用 `syncSelection(index)`。有效拖动松手只触发一次子控件的 `performClick()`。若应用拒绝切换，透镜回到原项。无需在拖动回调中重复导航。
4. 转发下表中的绘制、触摸和生命周期事件。镜片回弹时，可再次按住镜片或当前选项拖动。在纵向滚动容器中，可通过构造参数 `allowVerticalScroll` 让纵向手势交给父容器。

### 选择松手行为

示例通过 `selection.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE)` 实现拖出取消。若不设置，默认使用 `PREVIEW`。

| 策略 | 松手时的行为 |
| --- | --- |
| `PREVIEW`（默认） | 提交透镜的逻辑预览目标，在栏外松手也生效 |
| `INSIDE` | 在控件原始矩形内（含 4 dp 内边距）提交预览目标，在栏外取消 |
| `HIT_ITEM` | 提交松手点所在的原生子控件，在内边距或栏外取消 |

从选项边缘起拖时，手指可能先于透镜到达下一项。松手时才应用策略，拖出再返回仍可继续选择。命中范围不随透镜放大。
目标不可用、手势被取消或拖动中改用另一策略都会恢复原选项，不触发点击。
普通点击和无障碍操作沿用原生行为。

选择绑定不决定原生文字布局。长文字或大字体需要纵向重排时，保留原生完整内容并使用
原生绘制。绑定会拒绝不符合水平等宽布局的增强绘制；不能为保留材质强制截断文字。

## 自定义控件的生命周期

使用 `GlassSurface` 或 `GlassSelection` 时，转发下列事件。`GlassLayout` 已经处理了这些调用。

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

如果页面被遮住，但 View 的状态仍为 `VISIBLE`，调用 `setMaterialVisible(false)` 暂停材质，页面重新显示时设回 `true`。临时移出 View 时保留绑定，确定不再使用时才调用 `close()`。

需要在控件边界外显示阴影或放大效果时，用 `setOverflow(ancestor, viewport)` 把超出的部分绘制到指定祖先的覆盖层。范围受祖先和可见区域限制。按住、拖动与回弹时，回放覆盖缩放和位移后的
玻璃与外阴影。如果直接父容器裁剪子 View，指定该父容器还可以恢复静止时被裁掉的阴影。
该操作复用已有绘制记录，保持触摸范围和背景取景尺寸。

绑定会确保没有原生背景的 ViewGroup 也能进入自定义绘制，关闭绑定时恢复原来的
`willNotDraw`。暂停时会清除原生按压状态并调用 `jumpDrawablesToCurrentState()`。
若原生背景使用 `RippleDrawable`，可用 `new PressFeedback(nativeRipple)` 包装每个控件
各自的波纹。它会保留原有颜色和形状，重建相同的原生 Drawable，清除仍在等待首次绘制的动画，避免页面恢复后重放先前的按压效果。波纹内容与遮罩必须提供 `ConstantState`。
自定义反馈 Drawable 由调用方提供等价的停止与恢复行为。

## 状态与资源所有权

通过 `status()` 判断绘制结果。只有 `RENDERED` 表示增强绘制成功。请为其他情况提供可用的原生背景、内容和操作。

| 状态 | 如何处理 |
| --- | --- |
| `NOT_READY` | 检查视图是否挂载、可见、有尺寸，背景和控件是否重叠。 |
| `UNSUPPORTED` | 检查系统版本、硬件加速、背景类型和选项布局。 |
| `DISABLED` | 检查会话是否启用，以及控件是否处于活动状态。 |
| `BUDGET_EXCEEDED` | 检查同时显示的控件及尺寸，空间释放后可自动恢复。 |
| `POLICY_RESTRICTED` | 检查省电、温度、动画和辅助功能设置，等待限制解除。 |
| `FAILED` | 检查会话的失败原因，保留原生绘制。 |
| `CLOSED` | 绑定已经关闭，不再使用。 |

页面重新显示时沿用原有会话，销毁持有会话的对象时调用 `session.close()`。
`setEnabled(false)` 可释放增强绘制使用的资源。再次启用时会重新评估条件，但已经因失败而锁定的会话仍保持锁定。
多个材质会按显示尺寸共享绘制预算。使用 `material.setPriority(RecordingBudget.Priority.HIGH)`
为重要操作争取空间。默认 `NORMAL`，辅助控件可选 `LOW`。正在按住的控件优先。
未分到预算的控件保留原生绘制，空间释放后会自动重新评估，无需重建。
不要为每个控件分别创建会话绕开总预算，也不要通过重建会话自动重试渲染失败。
确有独立生命周期的界面可以拥有独立会话。
通过 `session.failure()` 和 `session.failureCause()` 查询失败原因。会话失败后不会自动重试。

背景能力、默认光学规则、临时策略、资源上限与失败范围的完整定义见
[Android 材质与渲染说明](../../doc/materials.md)。真实项目的外观、手感与资源消耗需要在目标设备验证。

## 本地依赖

如需从源码构建，保留上面的依赖声明。安装 JDK 17 和 Android SDK 36，配置 `ANDROID_HOME` 或本目录下的 `local.properties`。在仓库根目录执行以下命令，生成本地 Maven 仓库。

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
```

在使用 Fluvetro 的工程中，把 Gradle 属性 `fluvetroRepository` 设为 `native/android/build/repository` 的绝对路径。在工程的设置文件中用 `exclusiveContent` 指定只从该目录解析 Fluvetro。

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

从源码构建时，版本以 [gradle.properties](gradle.properties) 为准。
再次生成同版本本地制品后，使用 `--refresh-dependencies` 更新消费者缓存。
也可以运行 `:fluvetro:assembleRelease`，将 `fluvetro/build/outputs/aar/fluvetro-release.aar`
作为本地文件依赖。AAR 没有外部运行时依赖，并包含消费者 R8 规则与许可材料。
