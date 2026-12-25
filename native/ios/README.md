# UIKit integration

Use Xcode 26 or later and target iOS 13 or later. Add the package by URL in
Swift Package Manager or declare it in your package manifest.

```swift
.package(url: "https://github.com/sandroxy/fluvetro.git", exact: "1.0.0")
```

Link the product with `.product(name: "Fluvetro", package: "fluvetro")`.
For a local build, add the repository root as a local package instead.
Import `Fluvetro` in your UIKit code and call its APIs on the main actor.

## Static XCFramework

For releases that include `fluvetro-<version>.xcframework.zip`, compare its
SHA-256 with the matching entry in `fluvetro-native-<version>.json` on
[GitHub Releases](https://github.com/sandroxy/fluvetro/releases).
Extract `Fluvetro.xcframework` and add it to the app target under
**Frameworks, Libraries, and Embedded Content**. Select **Do Not Embed**.
The binary includes arm64 for devices and arm64 and x86_64 for the simulator.
Use the same `import Fluvetro` and UIKit APIs. Include the bundled notices
when distributing your app.

Choose one integration per target. The Swift package, static XCFramework,
React Native adapter and Uni plugins each supply the native implementation.
Linking two copies can cause duplicate symbols or conflicting types.

## Content and interactions

Insert a `GlassSurface` above the views that should be visible through it.
UIKit supplies the backdrop. No source registration or screenshot is needed.
Use real constraints or frames for the surface and put your own views in
`contentView`. Images retain their colors. The surface draws feedback without
transforming hit targets. A button inside the surface owns its own actions.
Use `setPressed(_:animated:)` from the control's highlight changes when the
whole material should respond. To make the light follow a touch, call
`setPressLocation(_:)` with its horizontal coordinate in surface points.
Without a location the light starts in the center. An action created with
`GlassControl` handles both the light and the press automatically.

```swift
let card = GlassSurface(frame: CGRect(x: 20, y: 80, width: 260, height: 96))
card.cornerRadius = 18
card.fallbackColor = .secondarySystemBackground
let title = UILabel(frame: card.bounds.insetBy(dx: 18, dy: 8))
title.text = "Favorites"
card.contentView.addSubview(title)
view.addSubview(card)
```

For a native action or an equal-width selector, use `GlassControl`.
A tap commits a different enabled item once. Drag the current lens to preview,
release to commit, or cancel to restore. The app owns the selected value across
configuration changes. The `change` callback runs after the local commit.
Use `allowVerticalScroll: true` inside vertical scroll views. The control
observes the effective layout direction and scales text with Dynamic Type.

```swift
let control = GlassControl(frame: CGRect(x: 20, y: 200, width: 300, height: 60))
control.accessibilityIdentifier = "favorites"
control.onEvent = { kind, index, status, message, height in
    if kind == "change" { print("Selected", index) }
    if kind == "layout" { print("Minimum height in points", height) }
}
let labels = [GlassLabel("Recent"), GlassLabel("Saved")]
var options = GlassOptions(.selection(labels, selected: 0), dark: traitCollection.userInterfaceStyle == .dark,
                           color: .label, selectedColor: .systemBlue, fallbackColor: .secondarySystemBackground)
try control.apply(options)
view.addSubview(control)
```

Use `.label(GlassLabel("Save"), clickable: true)` for an action. Invalid native
options throw and keep the last configuration. Keep the host's effective dark
appearance, colors, selection and geometry up to date. Observe `layout` and
allow at least `requiredHeight` points. Long options reflow into a vertical
list without the moving lens. Use weak captures for callbacks owned by the
view controller. Set `setPresented(false)` while a retained page is hidden.
Use `clear()` to withdraw a configuration and `close()` to end ownership.

## Selection preview

Press the selected item and drag horizontally. The lens can span two items.
While it moves, the portions of each icon and title under the lens take the
selected color, grow and bend into separate color channels near the rim.
The original buttons retain their touch and accessibility targets.

Set `options.dragReleasePolicy` before applying selection options.

| Policy | Result on release |
| --- | --- |
| `.preview` (default) | Commit the logical preview target even outside the control. |
| `.inside` | Commit that target inside the original control bounds, including the 4 pt inset. Cancel outside. |
| `.hitItem` | Commit the button whose frame contains the final point. Cancel in the inset or outside. |

Starting near an item's edge can put the finger over a different item before
the lens changes target. Only the final point matters, so a drag can leave
and return. A disabled target, cancellation or a policy change during a drag
restores the selection without a `change` event. Taps and accessibility
actions are unaffected.

With system glass and motion enabled, UIKit draws a shared outer contour
around the bar and the expanded lens. Metal refracts the inset panel, its
tint, highlights and glyphs together. The spaces above and below the inset
panel reveal the scene without a straight bar outline crossing the lens.
With Increase Contrast enabled, the bar's additional outline follows its
exposed edges. UIKit controls the brightness of the outer highlight.
In dark appearance, the selected item rests on a darker fill. The preview
uses the same fill as it settles and adds less light to the system reflection
during a press.

The panel follows the finger slightly. This shift and any adjustment near
the screen edge leave the selection boundaries unchanged. Updating the
selected index with the same appearance retargets the lens without sending
a new change event.

Leave room for the expanded lens and shadow, and avoid clipping the parent.
A stationary lens stops its display link. Hiding the page with
`setPresented(false)` cancels the preview and releases its textures.

The padded drawable is limited to 2,097,152 pixels and each mask dimension
to 8,192 pixels. Use RGB-compatible foreground colors. If the preview
cannot allocate or render its foreground, the control restores its buttons
and reports an `error` with status `FAILED` and a diagnostic message.
Selection remains available. A size change or a new configuration allows
another attempt.

## Material and fallback

On iOS 26 and later the body uses UIKit's clear glass with a separate tint
over the backdrop. The default overlay uses 40% off-white or near-black,
matching the Android input. Supply `bodyTint` on the surface or options for
a different color and alpha. For example, if bright content behind a dark
bar competes with its labels, try
`options.bodyTint = UIColor(white: 18.0 / 255, alpha: 0.73)`.
This masks more of the background color across the panel while keeping
the gaps around the inset panel clear. Set `bodyTint` back to `nil`
to restore the appearance-dependent default. For a busier backdrop,
you can also select `materialStyle = .regular`. Increased contrast favors
regular glass and a visible edge.
The system controls backdrop sampling, blur and reflections. Different system
versions, appearance settings and backgrounds can produce different results.
Keep foreground content legible over changing backgrounds.

`RENDERED` means a nonempty attached surface is using the system glass
effect. UIKit does not report individual GPU frame completion. Older systems
use system material and report `UNSUPPORTED`. Reduce Transparency takes
precedence and uses the supplied fallback color (`POLICY_RESTRICTED`).
Supply an opaque fallback. Reduce Motion suppresses press and travel animation.
A disabled control uses fallback drawing and stops input. A detached or cleared
control reports `NOT_READY`. A passive surface leaves child input to its owner.
