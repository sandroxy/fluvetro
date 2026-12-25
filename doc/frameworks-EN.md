# Using Fluvetro in React Native and Uni

[简体中文](frameworks.md)

Android adapters use `fluvetro-controls`. On iOS the adapters use the same
[UIKit controls](../native/ios/README.md) as native clients. The host sends
configuration and receives discrete events. Native code handles the material,
press feedback, selection preview and spring motion. For source builds, run the Gradle commands at the repository root with JDK 17
and Android SDK 36. For iOS builds use macOS, Xcode 26 or later and CocoaPods.

## React Native

These instructions use React Native 0.81, React 19 and the React Native
Gradle plugin. Set Android `minSdk` to at least 24. API 24–32 use native
fallback.
The iOS minimum is 15.1. Fabric and Paper expose the same JS API on both platforms.

Run `npm install @sandrox/fluvetro@1.0.0` in your app and enable
`mavenCentral()` in its Android dependency repositories. To install the release tarball,
verify `fluvetro-react-native-<version>.tgz` against its `.sha256` file and
install it with the app's package manager. For a local build,
run the following commands at the root of the Fluvetro repository.

```sh
native/android/gradlew -p native/android prepareReactNative
npm pack ./native/android/build/react-native --ignore-scripts --pack-destination native/android/build
```

Install the resulting `sandrox-fluvetro-*.tgz` in the app with its package manager.
Add `native/android/build/repository` to the app's dependency repositories as
shown in the [Android guide](../native/android/README-EN.md#local-dependency).
Enable autolinking and rebuild the Android application. The npm package contains
TypeScript, Codegen specs and Android adapter sources. Gradle resolves both
AARs at the package version. On iOS the package includes a podspec, the
bridge and the native Swift sources. Enable autolinking, run `pod install` in
the app's `ios` directory and build the resulting workspace. Avoid adding the
Fluvetro Swift package or XCFramework separately. Reinstall Pods after switching
architectures. A JS update alone cannot replace installed native code.

The [React Native example](../react-native/example/GlassExample.tsx) puts the
background subtree inside `GlassBackdrop` and places `GlassView` beside it.
Pass an object through `options` and handle the events below in `onGlassEvent`.
The example updates selection and height. On iOS `GlassBackdrop` serves as a
layout container. UIKit uses the actual scene behind the control. Set `active: false` when a mounted
screen becomes inactive and restore it when the screen returns.

## Classic uni-app and uni-app x

Classic UTS and uni-app x can import the same module from the
[DCloud Marketplace](https://ext.dcloud.net.cn/plugin?name=Sandrox-Fluvetro).
Alternatively, download `fluvetro-uniapp-1.0.0.zip` from
[GitHub Releases](https://github.com/sandroxy/fluvetro/releases) and extract
it into `uni_modules/Sandrox-Fluvetro/`. For legacy, extract the separate
`fluvetro-uniapp-legacy-1.0.0.zip` into `nativeplugins/`.
Each package includes both Android libraries. Install one mode per app.
Replace the entire directory on upgrade and rebuild the custom runtime or app.

### Build Uni packages from source

Choose one command for your project.

```sh
native/android/gradlew -p native/android prepareUniLegacy -PclassicSdk=/path/to/classic/android
native/android/gradlew -p native/android prepareUniUts
```

Look under `native/android/build/uni/`. Classic UTS and uni-app x share
`uts/Sandrox-Fluvetro`. The compiler selects the entry point for your project.
Legacy uses `legacy/Sandrox-Fluvetro`.

The commands above package Android only. For both platforms append
`-PiosSdk=iphoneos` to the chosen command. For `legacy` also append
`-PclassicIosSdk=/path/to/classic/ios`, pointing to the directory containing
`SDK/inc` and `SDK/Libs/DCUniBase.framework`. The arm64 dynamic framework
targets the selected SDK and local Swift toolchain. To cross-compile for a simulator, use
`-PiosSdk=iphonesimulator`. With the 5.26 offline SDKs, the classic modes
target x86_64 by default. For Vapor, add `-PiosSimulatorArch=arm64`. Check the host and runtime architecture
before use. Regenerate and replace the plugin when
switching destinations. Embed and sign `Fluvetro.framework` in the app.
The device framework targets iOS 13. The Vapor example targets iOS 15.
The app must also meet the requirements of its host and runtime. The classic 5.26
offline SDK ships a `DCloudUTSExtAPI.framework` built for iOS 15. Before supporting
iOS 13 or 14, check the deployment targets of all frameworks linked into the app.

### Page integration

The examples target HBuilderX 5.26, Vue 3 and the matching offline SDKs.
Copy a page to the app's `pages` directory and register its path without the
extension in `pages.json`.

| Mode | Installation and page |
| --- | --- |
| `legacy` | Point `classicSdk` at the directory containing `SDK/libs/uniapp-v8-release.aar`. Copy the plugin directory to `nativeplugins/`, select the local native plugin in the app manifest and use the [nvue page](../uni/examples/GlassPage.nvue). |
| `uts` | Copy the plugin directory to `uni_modules/`. Keep the default easycom scanning enabled and use the same [nvue page](../uni/examples/GlassPage.nvue). |
| `x` | Copy the plugin directory to `uni_modules/`. Follow the [uvue page](../uni/examples/GlassPage.uvue) to bind a native control to `native-view`. |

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

In uni-app x, create `FluvetroView(event.detail.element, json)` in the
[native-view init handler](https://doc.dcloud.net.cn/uni-app-x/component/native-view.html).
Call `configure(json)` for updates. On iOS the plugin calls `bindIOSView`.
Guard the import, setup and cleanup of `FluvetroSource` with `APP-ANDROID`.
On Android, in `onReady`, obtain a separate background
element and create `FluvetroSource(element, name)`. Keep a separate native
view for the background as in the example with `:flatten="false"`. If
[`getAndroidView()`](https://doc.dcloud.net.cn/uni-app-x/api/dom/element.html)
returns null, the plugin checks the same element on window layout changes
and removes the listener once bound. An invalid name or no Activity to
observe raises an error. If the element never gets a native view,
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
background. Both adapters validate `source`, `baseColor`, `priority` and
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
and gesture animations on the control.

### Custom content

Omit `items` and `label` to create a passive surface. In RN, wrap images, text
or buttons in `GlassSurface`. Pass the same base options and event callback as
for `GlassView`. The outer View determines the bounds of the material.

```tsx
<GlassSurface options={{...base, radius: 18, bodyTint: '#8FF5F6FA'}}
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
| `bodyTint` | Optional color and alpha over the material. Omit for the appearance default. Fallback uses `fallbackColor`. |
| `priority` | `low`, `normal` (default) or `high`. A held control takes precedence. |
| `allowTextures` | Defaults to false. Opt in only for authorized, unprotected hardware textures. |
| `source` | Required. Use 1–128 ASCII letters, digits, periods, underscores or hyphens. |
| `dark`, `baseColor`, `fallbackColor` | Required. Effective dark appearance, color behind transparent background pixels, and the native fallback fill. |
| `color`, `selectedColor` | Required colors for ordinary and selected content. |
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

- `preview` commits the logical lens target even outside the control.
- `inside` commits that target only within the original control rectangle,
  including the 4 dp (4 pt on iOS) inset. Use this for navigation that
  lets users cancel by releasing outside the bar.
- `hitItem` commits the native item under the finger. Releasing in the
  inset, outside the control or over a disabled item cancels the gesture.

When a drag starts near an edge, the finger can cross into the next item
before the lens changes target. Only the final point matters, so a drag
can leave and return. An unavailable target, cancellation or a policy
change during a drag preserves the selection without sending `change`.
These rules apply to native horizontal drags. Taps, accessibility actions
and vertical scroll arbitration are unchanged.

## Events and fallback

Events carry `kind`, `index`, `status`, `message` and `height`.
The index is -1 for an ordinary surface.

- `press` represents a native button click. A selector sends one `change`
  when it commits a different choice. The native selection changes immediately.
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
enabled click targets remain available during fallback. Framework controls
under the same window root share one budget and failure domain. Temporary
restrictions can clear. Remounting a control cannot clear a session failure.
Avoid recreation loops.
