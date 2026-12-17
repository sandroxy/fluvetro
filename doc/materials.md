# Material contract

Fluvetro provides native Android rendering and interaction bindings. The public
API has no navigation destinations, application theme lookup or framework
runtime dependency. All ownership, mutation, drawing and subscription operations
run on the Android main thread.

## Composition and geometry

An ordinary surface has no selected item and uses the optical body, content,
highlight, outer shadow and press light. A selector adds colored content and a
moving refractive lens. Both use one engine and the same rules. The ordinary
composition intentionally has no selected-content recording or moving lens;
omitting those semantics does not select another optical preset.

The current geometry is a capsule/circle or uniformly rounded rectangle. The
default radius is half the shorter side. An explicit pixel radius is clamped to
half the shorter side and participates in the same shader, clip and shadow
calculations. This is not arbitrary-path or large-panel support. Dimensions,
radius, position, native content, effective appearance and source are inputs;
there are no per-widget blur, refraction, light or spring overrides.

The optional ARGB body tint replaces only the overlay color and alpha. An ordinary
surface can preserve full-color content. Both choices leave the optical programs
and motion unchanged. The following default values define the shared optical recipe and the additional
layers used by a selector.

| Parameter | Value |
| --- | --- |
| Body blur and refraction band/amount | 8 dp, 24/24 dp |
| Colored-content backdrop | 8 dp blur; 24/24 dp band/amount multiplied by press |
| Moving lens | No additional blur; 10/14 dp band/amount multiplied by press; seven dispersion samples |
| Body tint | Light `#FAFAFA`, dark `#121212`, alpha 102/255 |
| Colored native content scale | 1 to 1.2 with press |
| Interactive light | Opaque white uniform; PLUS Paint alpha at 8% overall and 15% local, driven by the light spring |
| Outer shadow | 24 dp blur, 4 dp offset, 10% black |
| Lens inner shadow | Up to 8 dp blur/offset, 15% black with press |
| Body press scale | `1 + 16 dp / width * press` |
| Lens press scale target | `(height in dp + 14) / (height in dp - 8)` |

The optical source is recorded at stable scale in a compositing RenderNode.
Recording invalidation remains live; this is not a bitmap snapshot. Fixed blur
effects are reused until their inputs change. Original pixel/dp distinctions,
rounding and compositing order are retained. Moving opacity into the interactive
shader's white uniform is not equivalent to the current Paint-alpha composition.

Motion uses mass-one analytic springs. Position and press use damping/stiffness
1/1000; horizontal scale .6/250; vertical scale .7/250; velocity deformation
.5/300; panel return 1/300; interactive light .5/300. Thresholds are .001 except
velocity (.01) and panel displacement (.5 px). Selector velocity is the position
spring's analytic velocity divided by the number of intervals. Frames use elapsed
time and the system animator scale; the clock stops when settled or suspended.
Ordinary press release has no selection-distance condition.

## Background ownership

`BackdropSource` opens one connection per material. A connection owns its
target-relative geometry and an independently removable subscription. Closing
one cannot unsubscribe another. Content invalidation, scrolling, resize and
source/target movement update the recording on existing native frames. A source
must exclude the material itself and preserve Canvas state around its drawing.
Source changes and target motion are independent reasons to refresh.

`ViewBackdrop` records ordinary View content in an explicitly supplied Window.
The caller signals content changes with `invalidate()`. At pre-draw, the
connection checks source dirtiness, scrolling and relative geometry. Scrolling
an unrelated branch alone does not force another recording. Custom sources
must report their own changes via `updateGeometry()` or the invalidation
callback. `ViewBackdrop` checks window
identity, attachment, visibility, rectangular ancestor clipping and translation-only ancestry.
Clipping changes invalidate the recording. A hidden or fully disjoint source
reports `NOT_READY`; the base color alone cannot qualify as live content.
Root-relative visible bounds are
converted to screen coordinates before sampling, including in offset windows.
It rejects outline clips on the source branch, self-sampling, secure windows,
software layers and intersecting WebViews, SurfaceViews and other materials.
One source indexes exceptional layers once per traversal, skipping hidden
and clipped branches. Each target checks only intersecting layers including
its sampling margins. List length does not determine eligibility.

The opt-in TextureView path records the existing hardware layer. It requires
an attached, aligned, hardware-accelerated, unprotected texture. A missing
stream or zero buffer timestamp stays NOT_READY. A late first latch gets a
single deferred check per invalidation. TextureView retains its original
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

No source installs a constant frame loop, default full-screen bitmap cache or
bridge-driven per-frame animation. A custom source must declare unavailable and
unsupported cases honestly; a static image must not masquerade as a live source.
Custom providers own equivalent coordinate, clipping and recursion guarantees.

## Native semantics

Native controls own commands, click/focus/disabled state and accessibility. Visual
scaling does not change layout or hit bounds. Content callbacks draw native
labels/content only; calling the bound View's `draw()` recursively is invalid.
The supplied content is tinted by the effective appearance's content colors.

`GlassSelection` binds at least two horizontal equal-width native children, with
4 dp layout insets. It previews without changing committed state. Successful
release invokes one native child click; the native handler calls `syncSelection`
to accept the result. Cancellation, lost focus, hiding, disabled destinations or
an unaccepted native click restores the committed selection. RTL and pointer
handoff preserve the same state contract. The optional vertical-scroll arbitration
changes input ownership only, never the optical recipe. The release policy
uses the final active pointer in local coordinates. The preview target follows
accumulated travel from the grab point. Direct item hits use the laid-out
child rectangles, independent of parallax, window constraints and lens scale.

The host owns text measurement and reflow. Keep long labels and large fonts
readable; when a selector reflows vertically or needs unequal slots, use native
drawing. Do not truncate content just to retain enhanced rendering. Ordinary
surfaces do not impose a fixed content size or selection layout.

Temporary removal, ordinary detachment, focus/window visibility and final closure
are distinct hooks. Temporary restoration reconnects on the first draw after
valid ancestry is restored. Suspension clears native pressed state. `PressFeedback`
preserves a caller-supplied native ripple recipe while discarding queued animation
instances, including before the first native draw. Custom feedback remains the
caller's responsibility. `GlassLayout` forwards the suspension hooks;
custom bindings must follow the [Android integration guide](../native/android/README-EN.md).

## Admission, fallback and failure

The library's minimum API is 23. Enhanced drawing requires API 33+, a hardware
canvas, valid geometry/source and session admission. Unsupported systems use the
owner's ordinary native drawing. API-specific renderer and thermal types remain
isolated, with consumer rules preventing R8 cross-boundary optimization.

One `GlassSession` owns the total budget and failure domain for related surfaces.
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
enhanced drawing succeeded. The owner supplies its native fallback; the library
does not report fallback as optical success.

Power saving, high text contrast, invalid/zero animator scale and severe thermal
state temporarily restrict enhancement. Thermal restriction recovers at light
or normal; moderate preserves the prior state. UI-hidden and background-LRU
notifications release recordings without locking the session. Low-RAM/low-memory admission,
memory pressure, initialization, rendering and cleanup failures lock the session.
Re-enabling never clears that lock. Final close removes subscriptions, policy
listeners and reservations. Partial initialization cleans up previously acquired
resources.

## Platform scope

The [React Native and Uni adapters](frameworks-EN.md) use the same Android
bindings through an optional controls library. Verify native embedding, live
background availability and composition cost separately for each page renderer.
Only the Android native bindings take custom content callbacks. The adapters
accept labels, local drawable names and explicit native background subtrees.
See [development](../DEVELOPMENT.md) for source and device checks.
