# UIKit integration

Open the repository root as a local Swift package, link the `Fluvetro` product
to your iOS target, and import `Fluvetro`. Build with Xcode 26 or later. The
deployment target is iOS 13. Use UIKit objects on the main actor.

## Content and interactions

Insert a `GlassSurface` above the views that should be visible through it.
UIKit supplies the backdrop. No source registration or screenshot is needed.
Use real constraints or frames for the surface and put your own views in
`contentView`. Images retain their colors. The surface draws feedback without
transforming hit targets. A button inside the surface owns its own actions.
Use `setPressed(_:animated:)` from the control's highlight changes when the
whole material should respond.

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

## Material and fallback

On iOS 26 and later the body uses UIKit's clear glass with a separate tint
over the backdrop. The default overlay uses 40% off-white or near-black,
matching the Android input. Supply `bodyTint` on the surface or options for
a different color and alpha. Use `materialStyle = .regular` for a busier
backdrop. Increased contrast favors regular glass and a visible edge.
The system controls optical sampling, blur and reflections. Different system
versions, appearance settings and backgrounds can produce different results.
Keep foreground content legible over changing backgrounds.

`RENDERED` means a nonempty attached surface is using the system glass
effect. UIKit does not report individual GPU frame completion. Older systems
use system material and report `UNSUPPORTED`. Reduce Transparency takes
precedence and uses the supplied fallback color (`POLICY_RESTRICTED`).
Supply an opaque fallback. Reduce Motion suppresses press and travel animation.
A disabled control uses fallback drawing and stops input. A detached or cleared
control reports `NOT_READY`. A passive surface leaves child input to its owner.
