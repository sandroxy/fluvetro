# Fluvetro

[简体中文](README.md)

Fluvetro provides native glass surfaces, press feedback and selection preview
on Android and iOS. Android uses its own renderer. iOS uses UIKit materials.
Applications own content, effective appearance, actions and navigation.

## Capabilities and boundaries

- Ordinary surfaces need no selected item and can use a capsule, circle or
  uniformly rounded rectangle. Selection binding uses horizontal equal-width
  native children.
- Horizontal selectors commit the lens preview target on release by default.
  Hosts can require release inside the control or select the item under the finger.
- On Android, one optical engine, default composition and spring parameters apply across
  surfaces, without recipes selected by component category.
- On Android, backgrounds are explicit. Surfaces subscribe independently and share the
  designated session's resource budget and failure domain.
- Native Views retain layout, click, focus, disabled state and accessibility.
  Visual scaling does not enlarge hit bounds.
- When enhancement is unavailable, the caller retains its native drawing.
  States distinguish disabled, unsupported, budget exhaustion, temporary policy
  restriction and failure.

The Android libraries and Uni adapters require Android API 23 or later. The
React Native adapter requires API 24 or later. Host frameworks may require a
higher minimum. Enhancement requires API 33+, hardware acceleration and a
valid background source. `ViewBackdrop` supports ordinary Views
and opt-in hardware TextureViews in one window. Its exclusions, geometry and resource
boundaries are defined in the [material contract](doc/materials.md). A producer
can explicitly publish settled SurfaceView frames for asynchronous local sampling.

Use native Android Views or UIKit. Both platforms support React Native, classic uni-app
components (legacy and UTS for `app-nvue`), and uni-app x `native-view`.
Classic UTS and uni-app x share the `Sandrox-Fluvetro` module.
The current source cannot refract a regular `app-vue` page's WebView content.
There is no Flutter adapter.

Native iOS support starts at iOS 13. iOS 26 and later use system glass. Earlier
versions use system material. Reduce Transparency selects the fallback color.
When you drag a horizontal selector over system glass, Fluvetro uses Metal
to refract the inset panel, icons and text together. The clear rim reveals
the background and disperses colors. Reduce Motion disables this preview.
Both platforms share default tint values. Refraction and lighting respond to
the platform, backdrop and system preferences.

## Integration

| Platform | Install 1.0.0 | Guide |
| --- | --- | --- |
| Android | [Maven Central](https://central.sonatype.com/artifact/io.github.sandroxy/fluvetro) · `io.github.sandroxy:fluvetro:1.0.0` | [Native Views](native/android/README-EN.md) |
| iOS | Add `https://github.com/sandroxy/fluvetro.git` in Swift Package Manager and select version `1.0.0`, or use the static XCFramework when included in the release | [UIKit](native/ios/README.md) |
| React Native | [npm](https://www.npmjs.com/package/@sandrox/fluvetro) · `npm install @sandrox/fluvetro@1.0.0` | [Fabric and Paper](doc/frameworks-EN.md#react-native) |
| Classic uni-app UTS and uni-app x | Import `Sandrox-Fluvetro` from the [DCloud Marketplace](https://ext.dcloud.net.cn/plugin?name=Sandrox-Fluvetro) | [nvue and Vapor](doc/frameworks-EN.md#classic-uni-app-and-uni-app-x) |
| Classic uni-app legacy | Download `fluvetro-uniapp-legacy-1.0.0.zip` from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases) | [Native plugin](doc/frameworks-EN.md#classic-uni-app-and-uni-app-x) |

On Android use `GlassLayout` for an ordinary surface, `GlassSurface` for an existing
control, or `GlassSelection` for a choice container. Related surfaces can reuse one
`GlassSession`. Retain it while pages are temporarily hidden and close it when
the owner is destroyed. Check appearance, interaction and performance in the target app.

- [Material contract](doc/materials.md): defaults, background capabilities,
  interaction semantics, resources and failure ownership.
- [Development and checks](DEVELOPMENT.md): build entry points and verification scope.
- See the [changelog](CHANGELOG.md) for version history and [release guide](RELEASING.md) for package preparation.
- [Third-party sources and licenses](THIRD_PARTY_NOTICES.md).

Original code uses [Apache-2.0](LICENSE). Source attribution and modification
notices for the maintained port are distributed with the AAR.
