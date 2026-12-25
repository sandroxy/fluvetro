# UIKit integration

For a card with your own content, use `GlassSurface`. For a button or a draggable row of choices, use `GlassControl`. Both use UIKit materials. On iOS 26 and later the default is Liquid Glass. Earlier versions use a system material and keep the native content available.

## Swift Package Manager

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

## Put custom content on a card

Insert a `GlassSurface` above the views that should be visible through it.
UIKit supplies the backdrop. No source registration or screenshot is needed.
Set a frame or add Auto Layout constraints, then put your views in
`contentView`. Images retain their colors. The surface draws feedback without
transforming hit targets. A button inside the surface owns its own actions.
Use `setPressed(_:animated:)` from the control's highlight changes when the
whole material should respond. To make the light follow a touch, call
`setPressLocation(_:)` with its horizontal coordinate in surface points.
Without a location the light starts in the center. An action created with
`GlassControl` handles both the light and the press automatically.

In a view controller, add the card after adding your background views.

```swift
let card = GlassSurface(frame: CGRect(x: 20, y: 80, width: 260, height: 96))
card.cornerRadius = 18
card.fallbackColor = .secondarySystemBackground
let title = UILabel(frame: card.bounds.insetBy(dx: 18, dy: 8))
title.text = "Favorites"
card.contentView.addSubview(title)
view.addSubview(card)
```

## Add a selector

This view controller starts on the second item. Tap an enabled item or drag from the selected one. The preview does not change the page. When the selection changes, `onEvent` receives the new index after the control updates. Keep that value when you apply a new theme or restore the screen.

```swift
import UIKit
import Fluvetro

final class FavoritesController: UIViewController {
    private let bar = GlassControl(frame: .zero)
    private var selected = 1
    private var height: NSLayoutConstraint!
    private var appliedStyle: UIUserInterfaceStyle?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        view.addSubview(bar)
        bar.translatesAutoresizingMaskIntoConstraints = false
        let safe = view.safeAreaLayoutGuide
        height = bar.heightAnchor.constraint(equalToConstant: 60)
        NSLayoutConstraint.activate([
            bar.leadingAnchor.constraint(equalTo: safe.leadingAnchor, constant: 24),
            bar.trailingAnchor.constraint(equalTo: safe.trailingAnchor, constant: -24),
            bar.bottomAnchor.constraint(equalTo: safe.bottomAnchor, constant: -24),
            height
        ])
        bar.onEvent = { [weak self] kind, index, status, message, points in
            guard let self else { return }
            switch kind {
            case "change":
                self.selected = index
                self.title = index == 0 ? "Recent" : "Saved"
            case "layout":
                self.height.constant = max(60, CGFloat(points))
            case "error":
                print(status, message)
            default:
                break
            }
        }
        title = selected == 0 ? "Recent" : "Saved"
    }

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        let style = traitCollection.userInterfaceStyle
        guard style != appliedStyle else { return }
        let items = [GlassLabel("Recent"), GlassLabel("Saved")]
        var options = GlassOptions(
            .selection(items, selected: selected),
            dark: style == .dark,
            color: .label, selectedColor: .systemBlue,
            fallbackColor: .secondarySystemBackground
        )
        options.dragReleasePolicy = .inside
        do {
            try bar.apply(options)
            appliedStyle = style
        } catch {
            print("Invalid glass options", error)
        }
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        bar.setPresented(true)
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        bar.setPresented(false)
    }
}
```

`apply(_:)` validates the options before changing the control. Invalid values throw and leave the previous configuration intact. The example reapplies the selection when the color scheme changes and uses a weak capture because the controller owns the bar. Call `clear()` to remove the current configuration, or `close()` when retiring a control permanently. A closed control cannot be reused.

Each selector takes 2–32 labels and a zero-based index. Use `GlassLabel("Saved", icon: UIImage(systemName: "star"), enabled: true)` for a title with an icon. Long labels or large Dynamic Type sizes can trigger a vertical list without a moving lens. Allow at least `requiredHeight` points. Inside a vertical scroll view use `.selection(items, selected: selected, allowVerticalScroll: true)`. Layout follows the effective reading direction.

## Use a single button

For a button, replace the selection with `.label(GlassLabel("Save"), clickable: true)`, omit the release policy and handle `kind == "press"`. Its index is -1. Set `clickable` to `false` for a caption. For custom controls in a card, handle actions on the child views.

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
the lens changes target. The policy takes effect on release, so users can drag
outside and back in before letting go. A disabled target, cancellation or a policy change during a drag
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

## Troubleshoot a missing preview

Check that the bar has a nonzero size and is attached to a window. Use RGB-compatible foreground colors.
The preview can draw up to 2,097,152 pixels including padding, with a limit of 8,192 pixels on each mask axis. If the preview
cannot allocate or render its foreground, the control restores its buttons
and reports an `error` with status `FAILED` and a diagnostic message.
Selection remains available. A size change or a new configuration allows
another attempt.

## Material and fallback

On iOS 26 and later the body uses UIKit's clear glass with a separate tint
over the backdrop. The default overlay is off-white in light mode and near-black in dark mode, both at 40% opacity. Supply `bodyTint` on the surface or options for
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
A disabled control reports `DISABLED`, uses fallback drawing and stops input.
A detached or cleared control reports `NOT_READY`. A passive surface leaves input to its children.
Watch `GlassSurface.onStatusChange` or the `status` events from `GlassControl` to track these transitions.
