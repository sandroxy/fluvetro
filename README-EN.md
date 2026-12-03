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

The minimum Android API is 23. Enhancement requires API 33+, hardware
acceleration and a valid background source. `ViewBackdrop` currently supports
ordinary View content in one window; its exclusions, geometry and resource
boundaries are defined in the [material contract](doc/materials.md). It does not
automatically obtain WebView or independently composed surface backgrounds.

This repository implements Android only. RN, Uni and Flutter adapters are not
implemented, and there is no iOS implementation. Source and local artifacts can
be used for integration checks; visuals, interaction and performance require
separate acceptance in the actual application. No artifacts are publicly released.

## Integration

Build an AAR or local Maven repository from source and follow the
[Android guide](native/android/README-EN.md). Use `GlassLayout` for an ordinary
surface, `GlassSurface` for an existing control, or `GlassSelection` for a choice
container. Related surfaces reuse one `GlassSession`; retain it while pages are
temporarily hidden and close it when the logical owner is destroyed.

- [Android integration](native/android/README-EN.md): local dependencies, a complete
  example, lifecycle forwarding and native fallback.
- [Material contract](doc/materials.md): defaults, background capabilities,
  interaction semantics, resources and failure ownership.
- [Development and checks](DEVELOPMENT.md): build entry points and verification scope.
- [Third-party sources and licenses](THIRD_PARTY_NOTICES.md).

Original code uses [Apache-2.0](LICENSE). Source attribution and modification
notices for the maintained port are distributed with the AAR.
