# Optical sources

[source.json](source.json) pins the upstream AndroidLiquidGlass commit, source
fingerprints and whitespace-normalized AGSL hashes. [native-source.json](native-source.json)
pins the Java port's source revision and input hashes. Attribution and packaged
licenses are listed in the repository's [third-party notices](../../../../THIRD_PARTY_NOTICES.md).

`OpticalPrograms` retains the four upstream programs: inward refraction,
seven-sample chromatic dispersion, edge highlight and interactive light.
`OpticalRenderer` retains the native effect ordering, vibrancy matrix, inverse
sampling transforms, tint composition, shadows, highlight blending and recording
reuse. `Spring`, `PressMotion` and `SelectionMotion` retain the analytic mass-one
spring equations and default parameters. The maintained recipe and resource
contract are documented in [materials](../../../../doc/materials.md).

The source port used these programs in navigation and selection controls.
Fluvetro separates material composition from native selection semantics and
application commands. Appearance is explicit. Each background connection owns
its subscription and coordinates. The ordinary composition has one optical
body; the optional selector adds colored native content and a moving lens. A
uniform rounded-rectangle radius is a geometry input. No component category
changes the optical or spring constants.

The original native full-selector resource inventory is not an allocation
requirement: unused inner-shadow nodes for non-lens layers and the unused lens
interactive-light shader instance are omitted. The conservative logical pixel
reservations remain. No blur, refraction, shadow or highlight stage that draws
pixels is removed from the selector recipe.

The port's specialized opaque selector path, proportional choice-width correction
and page-specific overflow clipping are not inherited. Overflow replay instead
uses an explicit ancestor and visible viewport. These changes require real
consumer comparisons; identical program hashes alone do not prove identical
pixels, touch latency, driver compilation or resource cost.

`PressFeedback` also retains the native port's deferred-ripple disposal behavior.
Its caller supplies the native ripple; no application color or whole-row hotspot
rule is inherited. Bindings explicitly enable custom ViewGroup drawing and restore
the original flag on closure, including when no fallback background was supplied.
