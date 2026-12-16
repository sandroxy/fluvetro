# Fluvetro

[简体中文](README.md)

Fluvetro is a native Android library for iOS-inspired liquid glass materials and
interactions. It provides live background refraction, optical composition and
press motion, with optional selection-preview binding. Applications own content,
effective appearance, actions and navigation.

## Capabilities and boundaries

- Ordinary surfaces need no selected item and can use a capsule, circle or
  uniformly rounded rectangle. Selection binding uses horizontal equal-width
  native children.
- One optical engine, default composition and spring parameters apply across
  surfaces, without recipes selected by component category.
- Backgrounds are explicit. Surfaces subscribe independently and share the
  designated session's resource budget and failure domain.
- Native Views retain layout, click, focus, disabled state and accessibility.
  Visual scaling does not enlarge hit bounds.
- When enhancement is unavailable, the caller retains its native drawing.
  States distinguish disabled, unsupported, budget exhaustion, temporary policy
  restriction and failure.

The native libraries and Uni adapters require Android API 23 or later. The
React Native adapter requires API 24 or later. Host frameworks may require a
higher minimum. Enhancement requires API 33+, hardware acceleration and a
valid background source. `ViewBackdrop` supports ordinary Views
and opt-in hardware TextureViews in one window. Its exclusions, geometry and resource
boundaries are defined in the [material contract](doc/materials.md). A producer
can explicitly publish settled SurfaceView frames for asynchronous local sampling.

Android integrations include native Views, React Native, classic uni-app
components (legacy and UTS for `app-nvue`), and uni-app x `native-view`.
The current source cannot refract a regular `app-vue` page's WebView content.
There is no iOS implementation or Flutter adapter. Artifacts are available only
through local builds. Verify appearance, interaction and performance in the target app.

## Integration

Build an AAR or local Maven repository from source and follow the
[Android guide](native/android/README-EN.md). Use `GlassLayout` for an ordinary
surface, `GlassSurface` for an existing control, or `GlassSelection` for a choice
container. Related surfaces reuse one `GlassSession`; retain it while pages are
temporarily hidden and close it when the logical owner is destroyed.

- [Android integration](native/android/README-EN.md) covers local dependencies,
  native bindings, lifecycle forwarding and fallback.
- [Framework integration](doc/frameworks-EN.md) covers installation, sources,
  configuration and events for React Native and all three Uni integrations.
- [Material contract](doc/materials.md): defaults, background capabilities,
  interaction semantics, resources and failure ownership.
- [Development and checks](DEVELOPMENT.md): build entry points and verification scope.
- [Third-party sources and licenses](THIRD_PARTY_NOTICES.md).

Original code uses [Apache-2.0](LICENSE). Source attribution and modification
notices for the maintained port are distributed with the AAR.
