# Using Fluvetro in React Native and Uni

[简体中文](frameworks.md)

For custom content, position your own views over a passive glass surface. For a single action use `label`. For a selector use `items` and `selected`. Native controls handle press feedback, dragging, refraction and spring motion. Supply options and update your page when a selection changes.

| Environment | Installation and example | Updates |
| --- | --- | --- |
| React Native | [Package guide](../react-native/README.md) | Pass an `options` object and read the event directly in `onGlassEvent`. |
| Classic uni-app UTS | [nvue example](../uni/examples/GlassPage.nvue) | Pass a `configuration` string and listen for `glassevent`. |
| uni-app x Vapor | [uvue example](../uni/examples/GlassPage.uvue) | Call `configure(json)` and listen for `glassevent`. |
| Classic native plugin | [Legacy package guide (Chinese)](../uni/legacy/readme.md) | Use the same nvue page as classic UTS. |

## React Native

These instructions target React Native 0.81 and React 19. Set Android `minSdk` to at least 24. Enable the React Native Gradle plugin and `mavenCentral()`. For iOS use Xcode 26 or later and target iOS 15.1 or later. Fabric and Paper share one JS API.

Run `npm install @sandrox/fluvetro` in your app directory. If you download `fluvetro-react-native-<version>.tgz` from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases), check its SHA-256 against the matching `.sha256` file and install the tarball with your package manager.

Enable autolinking. On Android, Gradle resolves the matching versions of the core and controls libraries. For iOS run `pod install` in the app's `ios` directory and build the generated workspace. The npm package includes the Swift sources. Link Fluvetro only once per target. Rebuild the native app after installing, upgrading or changing architectures. Reinstall Pods after an architecture change.

[GlassExample.tsx](../react-native/example/GlassExample.tsx) wraps the background in `GlassBackdrop` and places `GlassView` beside it. The page keeps the selection in sync and adjusts its height as text grows. On iOS, `GlassBackdrop` is a layout container. Set `active: false` while a mounted screen is hidden and restore it on return.

## Classic uni-app and uni-app x

Use HBuilderX 5.26 and the matching SDKs. The examples use Vue 3. Choose one archive from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases). UTS and x share the `Sandrox-Fluvetro` module. Both archives include the Android core and controls libraries. On upgrade, replace the entire plugin directory and rebuild the custom runtime or app.

| Archive | Installation | Device requirements |
| --- | --- | --- |
| `fluvetro-uniapp-<version>.zip` | Extract into `uni_modules/Sandrox-Fluvetro/`. Keep easycom scanning enabled for classic nvue. Use `native-view` with x Vapor. | Android API 23+, iOS 15+ on arm64 devices |
| `fluvetro-uniapp-legacy-<version>.zip` | Extract into `nativeplugins/` and select the local native plugin in the application manifest. For classic nvue only. | Android API 23+. The iOS device framework targets iOS 13. The classic 5.26 offline SDK requires iOS 15. |

Copy [GlassPage.nvue](../uni/examples/GlassPage.nvue) or [GlassPage.uvue](../uni/examples/GlassPage.uvue) to the app's `pages` directory. Register its path without the extension in `pages.json`. For local builds and simulator frameworks see the [development guide](../DEVELOPMENT.md#framework-consumers).

### Classic nvue

On Android in both classic modes, place `fluvetro-source` directly inside a separate
background container that retains its native View. Pass a complete JSON string
to `fluvetro-view` through `configuration`. Read `event.detail` in
`@glassevent`. Classic pages on iOS use only `fluvetro-view`. Guard the source
marker with a platform check as shown in the example. This path cannot sample live WebView pixels in regular
`app-vue` pages.

The classic UTS easycom components register the native views on first load.
If automatic scanning is disabled, import and register `fluvetro-view` on the page
from `@/uni_modules/Sandrox-Fluvetro/components/fluvetro-view/fluvetro-view.vue`.
Do the same for `fluvetro-source` on Android. Offline builds must compile the
exported Kotlin or Swift sources and include their dependencies. Include
`GlassNvueComponent.swift` on iOS. No manual component registry entries are needed.

### uni-app x Vapor

Call `new FluvetroView(event.detail.element, json)` in the
[native-view init handler](https://doc.dcloud.net.cn/uni-app-x/component/native-view.html).
Call `configure(json)` for updates. On iOS the plugin calls `bindIOSView`.
Guard the import, setup and cleanup of `FluvetroSource` with `APP-ANDROID`.
On Android, in `onReady`, obtain a separate background
element and call `new FluvetroSource(element, name)`. Keep a separate native
view for the background as in the example with `:flatten="false"`. If
[`getAndroidView()`](https://doc.dcloud.net.cn/uni-app-x/api/dom/element.html)
returns null, the plugin checks the same element on window layout changes
and removes the listener once bound. The plugin reports an error if the name is invalid or it needs to observe layout changes without an Activity. If the element never gets a native view,
`source.isBound()` stays false and controls remain `NOT_READY`. Check the
control's status separately after binding. Call `setPresented(false)` when
hidden and pass `true` on return. Call `destroy()` on each created object and discard
references before replacement or unmount, including while waiting for a view.
The example targets Vapor. To let shadows and press feedback extend beyond
the rectangle, set `overflow: visible` on `native-view` and any parents where
overflow is appropriate. Read fields such as `kind` and
`index` directly from `event.detail`. In bytecode mode this object does
not expose UTS methods such as `getString()`. Check other renderers separately.

## Background and layout

UIKit composites views behind the glass. Place the control above the visible
background. Both platforms validate `source`, `baseColor`, `priority` and
`allowTextures`. Only Android uses these fields for capture.

On Android, source and target must be visible, overlap and belong to the same Activity
window. One source can serve multiple controls. Give each source a unique name
in the window. Keep glass outside the background subtree. Missing or disjoint
sources yield `NOT_READY`. Duplicate names, recursion, secure windows and
unsupported content trigger fallback. Set `allowTextures` only when authorized
to record a hardware TextureView. This does not enable WebView or SurfaceView
recording. A native host can register a trusted `BackdropSource` with
`new GlassSource(view, name, provider)` and refer to that name from the page.
The provider owns the base fill, content authorization and frame signals.
For example, a native host can publish settled frames with `SurfaceBackdrop`.
Dispose of the controls and registration before closing the provider.
See the [material contract](materials.md#background-ownership).

Controls with the same backdrop, base color and texture settings share layer checks. Each surface still incurs a drawing cost. Consider virtualizing long lists and check for clipping and stutter during scrolling.

Android handles View invalidation, scrolling and relative motion. If custom
drawing changes pixels without invalidating its View, increment `revision`
on the React Native or classic source, or call `source.refresh()` in uni-app x.
Avoid per-frame JS position updates and image transfers.

Size each control explicitly. The control owns its internal padding. Apply extra
spacing outside it and handle `layout` events when the font scale changes.
Leave room for expansion and shadows in its
parent while respecting scroll clipping. Let the control draw its background
and content. Avoid framework backgrounds, borders, scaling, extra touch layers
and gesture animations on the control.

### Custom content

Omit `items` and `label` to create a passive surface. In RN, wrap images, text
or buttons in `GlassSurface`. Pass the same base options and event callback as
for `GlassView`. The outer View determines the bounds of the material.

This fragment reuses `colors` and the `handle` callback from the [package guide](../react-native/README.md). Define `open` in the app and import `Pressable` and `Text` from `react-native` and `GlassSurface` from `@sandrox/fluvetro`.

```tsx
<GlassSurface options={{...colors, radius: 18, bodyTint: '#8FF5F6FA'}}
  style={{width: 264, height: 92, padding: 20}} onGlassEvent={handle}>
  <Pressable onPress={open}><Text>Open</Text></Pressable>
</GlassSurface>
```

In Uni, place the passive material and a separate content layer at the same
position and size in a common parent. Use `fluvetro-view` in nvue and
`native-view` in uvue. Place content after the material as a sibling.
The host owns focus, clicks, disabled state and clipping for that content.
Leave native buttons and selectors in charge of their own touch areas.

## Configuration

Send a complete snapshot with JSON booleans and colors in `#RRGGBB` or
`#AARRGGBB` form. Unknown options and invalid updates emit `error` and leave
the last valid configuration intact. An empty string clears the control in Uni.

| Field | Meaning |
| --- | --- |
| `source` | Required. Use 1–128 ASCII letters, digits, periods, underscores or hyphens. |
| `dark`, `baseColor`, `fallbackColor` | Required. Effective dark appearance, color behind transparent background pixels, and the native fallback fill. |
| `color`, `selectedColor` | Required colors for ordinary and selected content. |
| `bodyTint` | Optional overlay. Defaults to `#66FAFAFA` in light mode and `#66121212` in dark mode. Fallback uses `fallbackColor`. |
| `priority` | Android gives a held control precedence, then allocates resources by `high`, `normal` (default) or `low` priority. |
| `allowTextures` | Defaults to false. Enable only for unprotected hardware textures you have permission to sample. |
| `radius`, `textSize` | Radius in dp from 0 to 4096, defaulting to half the shorter side. Text size in sp from 1 to 256, defaulting to 14. iOS uses points for both and scales text with Dynamic Type. |
| `enabled`, `active` | Both default to true. They represent enabled input and an active page. Either being false disables enhancement and input. The host controls visibility. |
| `label`, `clickable` | Omit the label for an empty surface. Labeled surfaces are clickable by default. Pass false to display content only. |
| `items`, `selected` | Supply 2–32 labels and a valid zero-based index. Omit `label` and `clickable` for a selector. |
| `allowVerticalScroll` | Selectors only. Defaults to false. Set true in a vertical scrolling parent. |
| `dragReleasePolicy` | Selectors only. Accepts `preview` (default), `inside` or `hitItem`. Values are case-sensitive. |

Use a nonblank string or `{"text":"Open","enabled":true,"icon":"ic_open"}`
for each label. Text may contain up to 1024 UTF-16 code units. The optional
icon names an Android drawable with intrinsic dimensions from your application.
Use `tools:keep` to preserve dynamically referenced resources when shrinking.
On iOS, use an app asset name or a system symbol such as `system:star.fill`.
Choose a name available on the target platform.
The entire configuration is limited to 32768 UTF-16 code units.
Set an individual item's `enabled` to false to disable it. Text and icon
opacity follow the Android theme's `disabledAlpha`, defaulting to half the
original opacity when unspecified. Other choices remain available.

### Drag release

Set `dragReleasePolicy` alongside `items` and `selected` in React Native
`options` or the Uni configuration object.

- `preview` selects the item being previewed, even on release outside the control.
- `inside` selects the previewed item only on release inside the original bounds,
  including the 4 dp (4 pt on iOS) inset. Use this for navigation that
  lets users cancel by releasing outside the bar.
- `hitItem` selects the item under the finger. Releasing in the
  inset, outside the control or over a disabled item cancels the gesture.

When a drag starts near an edge, the finger can cross into the next item
before the lens changes target. The policy is evaluated on release. A drag can leave the bar and return. An unavailable target, cancellation or a policy
change during a drag preserves the selection without sending `change`.
These rules apply to native horizontal drags. Taps, accessibility actions
and vertical scroll arbitration are unchanged.

## Events and fallback

Events carry `kind`, `index`, `status`, `message` and `height`.
The index is -1 for an ordinary surface.

- `press` represents a native button click. A selector sends one `change`
  when the selection changes. The native selection changes immediately.
  Put `index` in the next configuration. Preview and cancellation do not commit.
- `layout` reports the minimum content height through `height` in Android dp or iOS points. Convert it
  to page layout units and allocate enough space. When equal slots cannot fit
  the labels, a vertical native layout takes over and reports `UNSUPPORTED`.
  Fixed example sizes suit only the example text.
- `error` reports `INVALID_CONFIGURATION` with a diagnostic `message`.
  If the iOS selector cannot render the foreground, it reports `FAILED`
  with a diagnostic message and restores the native buttons for selection.
- `status` reports rendering transitions. `RENDERED` indicates an active enhanced effect. Other outcomes include `NOT_READY`, `DISABLED`, `UNSUPPORTED`,
  `BUDGET_EXCEEDED`, `POLICY_RESTRICTED` and `FAILED`.
  Clearing a mounted control sets its status to `NOT_READY` and its index to
  -1. Asynchronous notifications report the latest transition. Repeated clears
  do not duplicate events, and unmounting cancels pending notifications.

On iOS 26 and later, `RENDERED` means an attached, nonempty surface uses
system glass. UIKit does not report GPU frame completion. Earlier versions
use system material and report `UNSUPPORTED`. Reduce Transparency uses the
fallback fill and reports `POLICY_RESTRICTED`.
Horizontal selectors use Metal to refract the inset panel, icons and text
over system glass. Allow the expanded lens and its shadow to extend beyond
the parent's bounds. Reduce Motion disables this preview.

Android enhancement requires API 33+ and hardware acceleration. Native content and
enabled click targets remain available during fallback. Controls under the same window root share rendering resources. A session failure affects all of them. Temporary
restrictions can clear. Remounting a control cannot clear a session failure.
Avoid recreation loops.
