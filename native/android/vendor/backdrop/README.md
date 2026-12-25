# Android rendering sources and modifications

[source.json](source.json) pins the upstream AndroidLiquidGlass commit, source
fingerprints and whitespace-normalized AGSL hashes. [native-source.json](native-source.json)
pins the Java port's source revision and input hashes. Attribution and packaged
licenses are listed in the repository's [third-party notices](../../../../THIRD_PARTY_NOTICES.md).

`OpticalPrograms` retains the upstream programs for inward refraction, seven-sample chromatic dispersion, edge highlights and interactive light.
`OpticalRenderer` retains the native effect ordering, vibrancy matrix, inverse
sampling transforms, tint composition, shadows, highlight blending and recording
reuse. `Spring`, `PressMotion` and `SelectionMotion` retain the analytic mass-one
spring equations and default parameters. The maintained recipe and resource
contract are documented in [materials](../../../../doc/materials.md).

The original port used these programs in navigation and selection controls.
Fluvetro separates the material from selection and app actions. The caller
supplies appearance. Each connection tracks its own coordinates and subscription.
Ordinary surfaces use the same optical body as selectors. A selector adds a
colored content pass and a moving lens. Corner radius affects geometry only.

The renderer omits unused inner-shadow nodes on non-lens layers and the
unused interactive-light shader on the lens. The budget still includes the
original conservative pixel reservations. The blur, refraction, shadow
and highlight passes that contribute visible pixels are preserved.

The port's specialized opaque selector path, proportional choice-width correction
and page-specific overflow clipping are not inherited. Overflow replay instead
uses an explicit ancestor and visible viewport. Compare the result in a host app. Even with identical shader hashes, the rendered pixels, touch latency, driver compilation and resource use can differ.

`PressFeedback` also retains the native port's deferred-ripple disposal behavior.
The caller supplies the native ripple, its color and the rules for placing the hotspot. Bindings explicitly enable custom ViewGroup drawing and restore
the original flag on closure, including when no fallback background was supplied.
