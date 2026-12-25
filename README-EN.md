# Fluvetro

[简体中文](README.md)

Fluvetro brings liquid glass to Android and iOS apps. Let a list scroll under a floating glass button, or give a tab bar a lens that moves under the user's finger.

Press the selected tab and drag. As the lens slides between tabs, the parts of each icon and title beneath it take on the selected color, grow slightly and bend near the rim. Users can explore the choices without switching screens until they release.

## Choose a control

- **Cards and overlays.** Place text, images or existing controls over a rounded rectangle, capsule or circle. The content keeps its own touch and accessibility behavior.
- **Buttons.** The glass expands on press, a highlight follows the touch and the button springs back on release. Its hit area stays the same size.
- **Tab bars and segmented controls.** Tap an option or drag from the selected one. By default, releasing selects the previewed option, even outside the bar. You can also cancel on release outside the bar or select the item under the finger.

Your app supplies the content and theme and handles navigation. Use the default light and dark tints, or choose your own tint and opacity, text and icon colors, corner radius and font size. Lighting and refraction vary with the platform, backdrop and system settings.

## Installation

| Platform | Get started |
| --- | --- |
| [Android Views](native/android/README-EN.md) | Add `io.github.sandroxy:fluvetro` from [Maven Central](https://central.sonatype.com/artifact/io.github.sandroxy/fluvetro). Use `GlassLayout` for a new container, `GlassSurface` for an existing view or `GlassSelection` for equal-width choices. |
| [UIKit](native/ios/README.md) | Add `https://github.com/sandroxy/fluvetro.git` in Swift Package Manager or download the static XCFramework from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases). |
| [React Native](doc/frameworks-EN.md#react-native) | Run `npm install @sandrox/fluvetro`. Fabric and Paper share the same [JS API](react-native/README.md). |
| [Classic uni-app UTS and uni-app x](doc/frameworks-EN.md#classic-uni-app-and-uni-app-x) | Download the Uni ZIP from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases). Classic Vue 3 nvue and uni-app x Vapor share the `Sandrox-Fluvetro` module. |
| [Classic uni-app native plugin](doc/frameworks-EN.md#classic-uni-app-and-uni-app-x) | For nvue, you can instead install the separate legacy ZIP in `nativeplugins`. Choose one Uni integration per app. |

The [framework guide](doc/frameworks-EN.md) covers system requirements, installation, options and events. The plugin cannot refract live WebView content on classic App Vue pages. There is no Flutter adapter.

## What to expect on each device

**Android.** The native library and Uni adapters require API 23 or later. The React Native adapter requires API 24 or later. Live refraction needs Android 13 (API 33) or later, hardware acceleration and a usable backdrop. You specify which view to sample. Several controls can share a backdrop. Sampling textures such as a live map requires explicit permission from your app. If the effect is unavailable, controls keep their native content and enabled actions.

**iOS.** The native library supports iOS 13 and later. On iOS 26 and later, UIKit supplies Liquid Glass and Metal refracts the panel, icons and text during a drag. Earlier systems use a system material. Reduce Motion turns off the animated refraction preview. Reduce Transparency replaces the effect with your fallback color. Frameworks and apps may require a newer OS.

## Further reading

- [Android materials and resources](doc/materials.md) explains live backdrops, optical defaults, resource limits and fallback behavior.
- [Changelog](CHANGELOG.md) · [Development and testing](DEVELOPMENT.md) · [Release guide](RELEASING.md)

Fluvetro's original code is licensed under [Apache-2.0](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md) for the origins of the Android optical programs, the native port and subsequent changes.
