# Using Fluvetro in Android framework pages

[简体中文](frameworks.md)

React Native and Uni share `fluvetro-controls`. It uses `GlassSurface` and
`GlassSelection` for native recording, optics, press feedback, dragging and
spring motion. Pages supply configuration and receive discrete events.
Install JDK 17 and Android SDK 36. Run the commands below at the repository
root to prepare local artifacts.

## React Native

These instructions use React Native 0.81, React 19 and the React Native
Gradle plugin. Set Android `minSdk` to at least 24. API 24–32 use native
fallback.
Fabric and Paper share component registration and Codegen definitions.

```sh
native/android/gradlew -p native/android prepareReactNative
npm pack ./native/android/build/react-native --ignore-scripts --pack-destination native/android/build
```

Install the resulting `sandrox-fluvetro-*.tgz` in the app with its package manager.
Add `native/android/build/repository` to the app's dependency repositories as
shown in the [Android guide](../native/android/README-EN.md#local-dependency).
Enable autolinking and rebuild the Android application. The npm package contains
TypeScript, Codegen specs and Android adapter sources. Gradle resolves both
AARs at the package version. A JS update alone cannot replace installed native code.

The [React Native example](../react-native/example/GlassExample.tsx) puts the
background subtree inside `GlassBackdrop` and places `GlassView` beside it.
Pass an object through `options` and handle the events below in `onGlassEvent`.
The example updates selection and height. Set `active: false` when a mounted
screen becomes inactive and restore it when the screen returns.

## Classic uni-app and uni-app x

Choose one command for your project. Each directory includes both Android
libraries. Install one mode per app. Replace the entire directory on upgrade
and rebuild the custom runtime or app that contains the native components.

```sh
native/android/gradlew -p native/android prepareUniLegacy -PclassicSdk=/path/to/classic/android
native/android/gradlew -p native/android prepareUniUts
native/android/gradlew -p native/android prepareUniX
```

Find the plugin under `native/android/build/uni/<mode>/Sandrox-Fluvetro`.
The examples target HBuilderX 5.26, Vue 3 and the corresponding Android SDKs.
Copy a page to the app's `pages` directory and register its path without the
extension in `pages.json`.

| Mode | Installation and page |
| --- | --- |
| `legacy` | Point `classicSdk` at the directory containing `SDK/libs/uniapp-v8-release.aar`. Copy the plugin directory to `nativeplugins/`, select the local native plugin in the app manifest and use the [nvue page](../uni/examples/GlassPage.nvue). |
| `uts` | Copy the plugin directory to `uni_modules/`. UTS compatibility mode registers both components for the same [nvue page](../uni/examples/GlassPage.nvue). |
| `x` | Copy the plugin directory to `uni_modules/`. Follow the [uvue page](../uni/examples/GlassPage.uvue) to bind an Android control to `native-view`. |

In both classic modes, place `fluvetro-source` directly inside a separate
background container that retains its native View. Pass a complete JSON string
to `fluvetro-view` through `configuration`. Read `event.detail` in
`@glassevent`. This path cannot sample live WebView pixels in regular
`app-vue` pages.

For a manually assembled classic UTS offline project, inspect `components` in
the compiler output at `uni_modules/Sandrox-Fluvetro/utssdk/app-android/config.json`.
If the template leaves `fluvetro-source` and `fluvetro-view` unregistered, add
one entry per component to `nativePlugins[].plugins` in the app's
`assets/dcloud_uniplugins.json`. Set `type` to `component` and copy each
`name` and full `class` from the corresponding generated entry. The classes
typically end in `FluvetroSourceComponent` and `FluvetroViewComponent`,
respectively. Preserve other plugins and avoid duplicate registrations.
Install the `x` directory separately for Vapor so classic registrations stay out of its
`native-view` integration.

In uni-app x, create `FluvetroView(event.detail.element, json)` in the
[native-view init handler](https://doc.dcloud.net.cn/uni-app-x/component/native-view.html).
Call `configure(json)` for updates. In `onReady`, obtain a separate background
element and create `FluvetroSource(element, name)`. Keep a separate native
view for the background as in the example with `:flatten="false"`. If
[`getAndroidView()`](https://doc.dcloud.net.cn/uni-app-x/api/dom/element.html)
returns null, the plugin checks the same element on window layout changes
and removes the listener once bound. An invalid name or no Activity to
observe raises an error. If the element never gets a native view,
`source.isBound()` stays false and controls remain `NOT_READY`. Check the
control's status separately after binding. Call `setPresented(false)` when
hidden and pass `true` on return. Call `destroy()` on both objects and discard
references before replacement or unmount, including while waiting for a view.
The example targets Android Vapor. Read fields such as `kind` and
`index` directly from `event.detail`. In bytecode mode this object does
not expose UTS methods such as `getString()`. Check other renderers separately.

## Background and layout

Source and target must be visible, overlap and belong to the same Activity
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

Controls using the same source, base color and texture permission share layer
inspection. Row count alone does not trigger fallback. Virtualize long lists
where appropriate and check content and shadows while scrolling.

Android handles View invalidation, scrolling and relative motion. If custom
drawing changes pixels without invalidating its View, increment `revision`
on the React Native or classic source, or call `source.refresh()` in uni-app x.
Avoid per-frame JS position updates and image transfers.

Size each control explicitly. The control owns its internal padding. Apply extra
spacing outside it and handle `layout` events when the font scale changes.
Leave room for expansion and shadows in its
parent while respecting scroll clipping. Layout edge rounding, clipping and the
actual background pixels affect comparisons. Let the control draw its background
and content. Avoid framework backgrounds, borders, scaling, extra touch layers
and gesture animations on the control. Use the native bindings for custom drawing.

## Configuration

Send a complete snapshot with JSON booleans and colors in `#RRGGBB` or
`#AARRGGBB` form. Unknown options and invalid updates emit `error` and leave
the last valid configuration intact. An empty string clears the control in Uni.

| Field | Meaning |
| --- | --- |
| `priority` | `low`, `normal` (default) or `high`. A held control takes precedence. |
| `allowTextures` | Defaults to false. Opt in only for authorized, unprotected hardware textures. |
| `source` | Required. Use 1–128 ASCII letters, digits, periods, underscores or hyphens. |
| `dark`, `baseColor`, `fallbackColor` | Required. Effective dark appearance, color behind transparent background pixels, and the native fallback fill. |
| `color`, `selectedColor` | Required colors for ordinary and selected content. |
| `radius`, `textSize` | Radius in dp from 0 to 4096, defaulting to half the shorter side. Text size in sp from 1 to 256, defaulting to 14. |
| `enabled`, `active` | Both default to true. They represent enabled input and an active page. Either being false disables enhancement and input. The host controls visibility. |
| `label`, `clickable` | Omit the label for an empty surface. Labeled surfaces are clickable by default. Pass false to display content only. |
| `items`, `selected` | Supply 2–32 labels and a valid zero-based index. Omit `label` and `clickable` for a selector. |
| `allowVerticalScroll` | Selectors only. Defaults to false. Set true in a vertical scrolling parent. |

Use a nonblank string or `{"text":"Open","enabled":true,"icon":"ic_open"}`
for each label. Text may contain up to 1024 UTF-16 code units. The optional
icon names an Android drawable with intrinsic dimensions from your application.
Use `tools:keep` to preserve dynamically referenced resources when shrinking.
The entire configuration is limited to 32768 UTF-16 code units.
Set an individual item's `enabled` to false to disable it. Text and icon
opacity follow the Android theme's `disabledAlpha`, defaulting to half the
original opacity when unspecified. Other choices remain available.

## Events and fallback

Events carry `kind`, `index`, `status`, `message` and `height`.
The index is -1 for an ordinary surface.

- `press` represents a native button click. A selector sends one `change`
  when it commits a different choice. The native selection changes immediately.
  Put `index` in the next configuration. Preview and cancellation do not commit.
- `layout` reports the minimum content height in dp through `height`. Convert it
  to page layout units and allocate enough space. When equal slots cannot fit
  the labels, a vertical native layout takes over and reports `UNSUPPORTED`.
  Fixed example sizes suit only the example text.
- `error` reports `INVALID_CONFIGURATION` with a diagnostic `message`.
- `status` reports rendering transitions. Only `RENDERED` indicates enhanced
  output. Other outcomes include `NOT_READY`, `DISABLED`, `UNSUPPORTED`,
  `BUDGET_EXCEEDED`, `POLICY_RESTRICTED` and `FAILED`.
  Clearing a mounted control sets its status to `NOT_READY` and its index to
  -1. Asynchronous notifications report the latest transition. Repeated clears
  do not duplicate events, and unmounting cancels pending notifications.

Enhancement requires API 33+ and hardware acceleration. Native content and
enabled click targets remain available during fallback. Framework controls
under the same window root share one budget and failure domain. Temporary
restrictions can clear. Remounting a control cannot clear a session failure.
Avoid recreation loops.
