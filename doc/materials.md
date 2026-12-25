# Android materials and rendering

Use this reference when choosing a backdrop, budgeting for several surfaces or diagnosing a fallback. For a first example, see [Android Views](../native/android/README-EN.md). For system materials and the Metal selection preview on iOS, see [UIKit integration](../native/ios/README.md).

All Android material operations, including drawing, subscriptions and disposal, run on the main thread. The app supplies the effective theme, content and actions. The native API requires no navigation or framework runtime.

## Composition and geometry

An ordinary surface combines the refracted background, native content, highlights, an outer shadow and a press highlight. A selector adds a second pass for selected content and a moving lens. Both use the same optical and motion parameters.

Use a capsule, circle or uniformly rounded rectangle. The default radius is half the shorter side. A larger explicit radius is clamped to that value. The shader, clip and shadow use the same radius in pixels. There is no arbitrary path API. Check the drawing limits below before choosing a large panel. Geometry, content, appearance and backdrop can vary per view. Blur, refraction, lighting and springs are shared across control types.

The optional ARGB body tint replaces only the overlay color and alpha. An ordinary
surface can preserve full-color content. Both choices leave the optical programs
and motion unchanged. The following default values define the shared optical recipe and the additional
layers used by a selector.

| Parameter | Value |
| --- | --- |
| Body | 8 dp blur, 24 dp refraction band and 24 dp refraction amount |
| Backdrop for selected content | 8 dp blur, 24 dp band and 24 dp refraction amount, both scaled by the press value |
| Moving lens | 10 dp band and 14 dp refraction amount, both scaled by the press value, with seven dispersion samples and no extra blur |
| Body tint | Light `#FAFAFA`, dark `#121212`, alpha 102/255 |
| Colored native content scale | 1 to 1.2 with press |
| Interactive light | Opaque white shader input with `PLUS` blending. At a spring value of 1, Paint alpha is 8% across the surface and 15% around the touch point. |
| Outer shadow | 24 dp blur, 4 dp offset, 10% black |
| Lens inner shadow | Up to 8 dp blur/offset, 15% black with press |
| Body press scale | `1 + 16 dp / width * press` |
| Lens press scale target | `(height in dp + 14) / (height in dp - 8)` |

The renderer records the backdrop at a stable scale in a RenderNode. It updates the recording when content changes and reuses fixed blur effects. Pixel rounding and the order of blending operations affect the result. In particular, applying alpha to the Paint in the interactive light pass produces a different result from changing the shader's white input.

The springs use a unit mass and an analytic solution. Each stops when both its displacement and its speed fall within tolerance. The speed threshold is 62.5 times the displacement threshold per second.

| Animated value | Damping ratio | Stiffness | Displacement threshold |
| --- | --- | --- | --- |
| Lens position and press | 1 | 1,000 | 0.001 |
| Horizontal scale | 0.6 | 250 | 0.001 |
| Vertical scale | 0.7 | 250 | 0.001 |
| Velocity deformation | 0.5 | 300 | 0.01 |
| Panel return | 1 | 300 | 0.5 px |
| Interactive light | 0.5 | 300 | 0.001 |

The selector divides the position spring's velocity by the number of intervals between choices. A single button can spring back immediately on release because it has no selection distance to cover. Motion follows elapsed time and the system animation scale. Frame callbacks stop when motion settles or the material is suspended.

## Background ownership

| Content behind the glass | Choose | When it updates |
| --- | --- | --- |
| Ordinary Views | `ViewBackdrop` | View invalidation, scrolling or a change in relative position |
| Hardware TextureView | `ViewBackdrop` with explicit texture access | New buffers reflected in the producer's view updates |
| A SurfaceView controlled by your app | `SurfaceBackdrop` | The app announces each stable frame |
| A source you render yourself | `BackdropSource` | Your implementation reports changes, visibility and availability |

`BackdropSource` opens one connection per material. A connection owns its
target-relative geometry and an independently removable subscription. Closing
one cannot unsubscribe another. Content invalidation, scrolling, resize and
source/target movement update the recording on existing native frames. A source
must exclude the material itself and preserve Canvas state around its drawing.
Source changes and target motion are independent reasons to refresh.

`ViewBackdrop` records ordinary View content in an explicitly supplied Window.
Call `ViewBackdrop.invalidate()` to signal a change to the sampled content. At pre-draw, the
connection checks source dirtiness, scrolling and relative geometry. Scrolling
an unrelated branch alone does not force another recording. Custom sources
must report their own changes via `updateGeometry()` or the invalidation
callback. `ViewBackdrop` checks window
identity, attachment, visibility, rectangular ancestor clipping and translation-only ancestry.
Clipping changes invalidate the recording. A hidden or fully disjoint source
reports `NOT_READY`. The base color alone cannot provide live content.
Root-relative visible bounds are
converted to screen coordinates before sampling, including in offset windows.
It rejects outline clips on the source branch, self-sampling, secure windows,
software layers and intersecting WebViews, SurfaceViews and other materials.
One source indexes exceptional layers once per traversal, skipping hidden
and clipped branches. Each target checks only intersecting layers including
its sampling margins. List length does not determine eligibility.

The opt-in TextureView path records the existing hardware layer. It requires
an attached, aligned, hardware-accelerated, unprotected texture. A missing
stream or a zero buffer timestamp yields `NOT_READY`. If the first buffer arrives late, the renderer checks once more after each invalidation. TextureView retains its original
listener. No bitmap readback or permanent frame loop is installed. Hosts must
authorize the content and verify that the producer propagates frame updates.
Use explicit source invalidation when the producer does not invalidate its View.

For an explicitly owned SurfaceView, `SurfaceBackdrop` accepts producer
notifications on the main thread and reads a padded local rectangle with
PixelCopy. Only a fully covered visible target on a same-window, aligned,
unprotected, one-to-one surface is eligible. Sibling decorations are excluded.
The producer must announce movement or replacement before pixels change.
Until another stable buffer is published, ordinary drawing stays active.
At most one copy per connected target runs at a time. Late results are dropped
on a generation or geometry change, release, loss of access or close. Timeout
or missing data waits for a new signal. Other PixelCopy errors disable that
sample. A new publication or changed region allows a new attempt.

Custom asynchronous sources can reserve a staging bitmap with
`Connection.bufferPixels()`. Validate geometry in `availability()` before
allocation, start or reuse an admitted sample in `prepare()`, then invalidate
on completion. Return READY from preparation only for a drawable sample.
`releaseBuffer()` must retire outstanding results as well as displayed buffers.

The built-in sources run on demand. They do not keep a full-screen bitmap or send per-frame updates across a framework bridge. A custom source must distinguish temporarily unavailable frames from unsupported content and enforce the same coordinate, clipping and recursion rules. Report a static fallback separately from a live sample.

## Native semantics

Native controls handle clicks, focus, disabled state and accessibility. Visual scaling leaves layout and hit bounds unchanged. A drawing callback supplies only the native label, icon or other content. Calling the bound View's `draw()` from this callback would recurse. By default the renderer tints the supplied content with the current foreground colors.

`GlassSelection` binds at least two equal-width native children in a horizontal row with a 4 dp inset. Call `syncSelection(index)` at setup and whenever the host accepts or restores a choice. During a drag the lens previews a choice while the committed value stays unchanged. A valid release invokes the target child's click handler once. Call `syncSelection` there to accept the result.

The lens returns to the committed selection if the drag is canceled, the view loses focus or becomes hidden, the target is disabled or the click handler declines the change. This also applies in right-to-left layouts and when control passes from one pointer to another. A vertically scrolling parent can take over vertical drags without changing the optical effect.

The preview follows the distance traveled from the initial grab point. A release policy that checks the final position uses the active pointer's local coordinates. Direct hits use the laid-out child rectangles, independent of parallax, window constraints and lens scale.

The host measures and lays out text. Keep long labels and large fonts readable. Switch to native drawing for vertical layouts or unequal slot widths. Ordinary surfaces impose no fixed content size or selection layout.

Handle temporary removal, detachment, focus changes, window visibility and permanent disposal separately. The first draw after a temporary removal reconnects the material once it has a valid parent hierarchy. Suspension clears the native pressed state. `PressFeedback` discards queued ripple animations, even before the first draw, while retaining the ripple settings supplied by the app. The app manages any custom feedback. `GlassLayout` forwards suspension events automatically. For custom bindings, follow the [Android integration guide](../native/android/README-EN.md).

## Admission, fallback and failure

The library's minimum API is 23. Enhanced drawing requires API 33+, a hardware
canvas, valid geometry/source and session admission. Unsupported systems use the
owner's ordinary native drawing. API-specific renderer and thermal types remain
isolated, with consumer rules preventing R8 cross-boundary optimization.

Related surfaces in a `GlassSession` share a drawing budget. A session failure affects all of them.
Retain it across page hiding/restoration. Do not create one session per button to
multiply the total allowance or recreate a failed session to retry automatically.
Independent logical UI owners may have independent sessions. Other native
renderers can join the same resource and failure domain through `Participant`
and the session's `RecordingBudget`.

| Logical recording limit | Value |
| --- | --- |
| Sampling margin | 32 px |
| Maximum edge | 4,096 px |
| Per node | Half the display area, bounded to 786,432–2,097,152 pixels |
| Per session | Four display areas, bounded to 4,718,592–16,777,216 pixels |

The session reads the application display metrics on activation and configuration
changes. These are working-set estimates for multi-pass controls. The floors
preserve room for a navigation bar on a small display. The ceilings bound work
on larger displays. Neither guarantees GPU memory usage or a particular frame
time. Inspect `pixelLimit()`, `nodePixelLimit()` and `pixels()` on the session
budget for the effective limits and committed area.

Selectors use the same pool as other materials. The estimate includes source
and motion margins, the maximum blur padding of the colored pass, shadows,
highlight layers and the lens's inner shadow. It does not reduce resolution or
alter the optical program. Invalid sizes and oversized nodes remain ineligible.

Explicit external reservations retain ownership until released. Within the
remaining space, a held control takes precedence, followed by HIGH, NORMAL
(the default) and LOW priority in request order. A waiting control uses native
drawing. Releasing a grant or changing priority, size or display can restore
the effect without a retry timer. The budget governs rendering only. No
navigation decision or automatic click results from a grant change.

`MaterialStatus` distinguishes disabled, not ready, unsupported, budget exceeded,
temporary policy restriction, failed, rendered and closed. Only `RENDERED` means
enhanced drawing succeeded. The host provides the native fallback.

Battery saver, high text contrast, a zero or invalid animation scale and severe thermal conditions temporarily disable the effect. Thermal restrictions lift at light or normal temperatures. A moderate reading leaves the previous state unchanged. UI-hidden and background-LRU notifications release recordings without locking the session.

A low-RAM or low-memory result at admission, memory pressure or a failure during initialization, drawing or cleanup locks the session. Re-enabling the session does not clear that lock. Closing it releases subscriptions, policy listeners and reservations. If initialization fails, the library releases the resources it has already acquired.

## Platform scope

The [React Native and Uni adapters](frameworks-EN.md) use Android's optional controls library for labels, local drawables and named native background subtrees. Only native bindings accept custom drawing callbacks. For arbitrary framework content, compose it over a passive surface. Check live background updates, clipping and drawing cost with the actual page renderer. See [development](../DEVELOPMENT.md) for device checks.
