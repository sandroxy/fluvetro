# Android integration

[简体中文](README.md)

Fluvetro uses native Views without Compose or a framework runtime. The minimum
API is 23; enhancement requires API 33+. Call APIs, subscriptions and drawing on
the main thread.

Native bindings need only `fluvetro`. React Native and Uni share the optional
`fluvetro-controls` library. See [framework integration](../../doc/frameworks-EN.md)
for installation and configuration.

## Maven Central

Enable `mavenCentral()` in the project's dependency repositories and add
the dependency to your application module.

```kotlin
dependencies {
    implementation("io.github.sandroxy:fluvetro:1.0.0")
}
```

## Local dependency

For a local build, keep the dependency declaration above. First, install JDK 17 and Android SDK 36, configure
`ANDROID_HOME` or this directory's ignored `local.properties`, then run from the
repository root:

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
```

The output is `native/android/build/repository`. Explicitly set the consumer's
`fluvetroRepository` Gradle property to that directory's absolute path and add
the Maven repository:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("fluvetroRepository").get()) } }
            filter {
                includeModule("io.github.sandroxy", "fluvetro")
                includeModule("io.github.sandroxy", "fluvetro-controls")
            }
        }
    }
}
```

For local builds, use the version in [gradle.properties](gradle.properties). After rebuilding local artifacts
under the same version, refresh consumer caches with `--refresh-dependencies`.
Alternatively, run `:fluvetro:assembleRelease` and use
`fluvetro/build/outputs/aar/fluvetro-release.aar` as a local file dependency. The
AAR has no external runtime dependencies and includes consumer R8 rules and
license material.

## Ordinary surface

The application owns and explicitly enables a `GlassSession`. Related surfaces
share it. The caller supplies effective appearance and colors; the library does
not infer them from a global theme. Create the following objects on the main thread:

```java
GlassSession session = new GlassSession(activity);
session.setEnabled(true);
ViewBackdrop backdrop = new ViewBackdrop(backgroundView, activity.getWindow(), backgroundColor);
GlassAppearance appearance = new GlassAppearance(dark, normalContentColor, selectedContentColor);
GlassLayout surface = new GlassLayout(activity, session, backdrop, appearance);
surface.setBackground(nativeFallbackDrawable);
surface.addView(nativeContentView);
surface.setOnClickListener(view -> runApplicationAction());
```

Place `backgroundView` and the glass surface in separate sibling branches in the
same window. The source must not contain the material itself. Give the surface
actual layout dimensions and allow room for visual overflow in its parents;
do not enlarge hit bounds to accommodate scaling. Call `backdrop.invalidate()`
after source content changes, including custom Canvas drawing. Multiple controls
may share a `ViewBackdrop`. Each subscription closes independently.

For content you are authorized to sample, use
`new ViewBackdrop(backgroundView, window, backgroundColor, true)` to record
hardware TextureViews directly. The producer keeps its listener. The default
constructor excludes textures. Missing buffers and a zero first timestamp
use native fallback. Check live updates, overlap and resumption in the target
map or video component. This path excludes SurfaceViews, WebViews and secure windows.

A live background requires local sampling and optical composition for each visible
surface. The session shares the resource budget. Each additional surface still has
a rendering cost. Share one `ViewBackdrop` across controls with the same content.
If a navigation bar should also refract overlays, give it a separate source branch
containing those overlays. Check scrolling, zooming, interaction and rest in an optimized build.

For an independently composed SurfaceView that you own and can sample, API 33+
also supports `new SurfaceBackdrop(surfaceView, window, backgroundColor)`.
Only use it when you can announce settled frames. Call `beginUpdate()` before
motion or content changes and `frameAvailable()` after queuing a stable frame,
including after creation, resizing or resumption. Controls draw their native
fallback while waiting. Multiple controls can share the source, each copying
only its own region. Close controls before closing the source. Prefer the
texture path for live video or continuous motion.

`GlassLayout` forwards lifecycle events and uses normal FrameLayout child layout.
Content is tinted with `GlassAppearance.contentColor`. Use
`surface.material().setPreserveContentColors(true)` for full-color photos and
badges. The optional fourth argument to `GlassAppearance` sets the ARGB tint
between the refracted backdrop and content. The default shape is a
capsule; equal width and height produce a circle. Use
`surface.material().setCornerRadius(radiusPixels)` for a uniformly rounded
rectangle, with a radius in actual pixels. Update `setAppearance`, the source's
base color and native fallback drawing together when effective appearance changes.

A complete, compilable Activity is provided in
[ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java).
The example uses an ordinary surface. Tapping it updates the native background beneath it.

## Existing controls and choice containers

`GlassSurface` binds an existing View. `Content.draw` draws only its native text,
icons or content; it must not call the bound View's `draw()` again. In the owner's
`draw`, first call `material.draw(canvas)` and use the original `super.draw(canvas)`
when it returns `false`.

`GlassSelection` binds at least two horizontal equal-width native children, with
4 dp insets on all sides of the container. Supply each child's native-content
drawing callback. Native children retain click ownership; their click or checked
handler calls `syncSelection(index)` to synchronize committed state. A valid drag release
invokes one native `performClick`. An unaccepted preview returns to the committed
selection. While the lens settles, a new drag can start on the moving lens or
the selected native child. `allowVerticalScroll` controls scroll arbitration
without changing optical parameters.

Use `selection.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE)`
to cancel releases outside the control.

| Policy | Result on release |
| --- | --- |
| `PREVIEW` (default) | Commit the logical preview target even outside the control. |
| `INSIDE` | Commit that target inside the original control rectangle, including its 4 dp padding. Cancel outside. |
| `HIT_ITEM` | Commit the native child under the finger. Cancel in padding or outside. |

Only the final point matters. A drag can leave and return. The enlarged lens
does not expand the hit area. A disabled target, cancellation or a policy
change during a drag restores the selection without a click. Ordinary taps
and accessibility actions keep their native behavior.

Selection binding does not own native text layout. Preserve full content and
native drawing when long labels or large fonts require vertical reflow. The
binding rejects enhanced drawing for layouts that are not horizontal equal slots.
Do not truncate text solely to keep enhancement.

Custom bindings must forward the complete lifecycle:

| Native event | Material call |
| --- | --- |
| Attach / detach | `attached()` / `detach()` |
| Layout | `geometryChangedByLayout()`, then `updateRegistration()` |
| View or window visibility change | `updateRegistration()` |
| Window focus change | `focusChanged(focused)` |
| `onRtlPropertiesChanged` | `directionChanged()` |
| Start / finish temporary detach | `startTemporaryDetach()` / `finishTemporaryDetach()` |
| Native content invalidation | `inkChanged()` |
| Ordinary surface drawable state / hotspot | `stateChanged()` / `hotspotChanged(x, y)` |
| Choice-container interception / touch | `intercept(event)` / `touch(event)` |

If the layout direction resolves to the same value, `directionChanged()` refreshes
text and icons while preserving the current gesture. Reversing the layout direction
cancels the preview and keeps the committed selection.

When a page is covered while remaining visible in the View hierarchy, the host
uses `setMaterialVisible(false)` and restores it to `true` when uncovered. Call
`close()` when a binding is no longer used; temporary detachment is not final
closure. Optional overflow can be replayed into an explicit ancestor's overlay
with `setOverflow(ancestor, viewport)`. The ancestor and visible viewport limit
the replay area. During a hold, drag or rebound, replay includes the transformed
glass and its outer shadows. When the selected ancestor is the immediate parent
and clips its children, replay also restores the missing resting shadow.
It reuses existing recordings and preserves touch bounds and backdrop dimensions.

The binding enables custom drawing even for a ViewGroup with no native background
and restores its original `willNotDraw` value on close. Suspension clears native
pressed state and calls `jumpDrawablesToCurrentState()`. For a native
`RippleDrawable`, wrap each control's own ripple with `new PressFeedback(nativeRipple)`.
It preserves the supplied colors and geometry while recreating the same native
drawable to discard animations queued before their first draw, preventing an old
press from replaying when the page returns. Ripple content and masks must expose
`ConstantState`. Custom feedback drawables require equivalent suspension and
restoration behavior from the caller.

## Status and resource ownership

`status()` reports the outcome. Only `RENDERED` means enhancement succeeded.
`NOT_READY`, `UNSUPPORTED`, `BUDGET_EXCEEDED`, `POLICY_RESTRICTED`, `DISABLED`,
`FAILED` and `CLOSED` remain distinct. Always provide usable native backgrounds,
content and actions; do not label native fallback as successful glass rendering.

Materials share a display-sized recording budget. Use
`material.setPriority(RecordingBudget.Priority.HIGH)` for primary actions or
`LOW` for secondary controls. The default is `NORMAL`. A held control takes
precedence. Waiting controls draw normally and are reconsidered automatically
when space becomes available.

Reuse the session after temporary hiding; call `session.close()` when its logical
owner is destroyed. `setEnabled(false)` releases enhanced resources. Re-enabling
reassesses conditions without clearing a failure lock. Do not create one session
per control to bypass the total budget, or recreate a session to retry rendering
failures automatically. UI owners with genuinely independent lifetimes may use
independent sessions.
Inspect `session.failure()` and `session.failureCause()` for failure details;
failures do not trigger automatic retries.

The [material contract](../../doc/materials.md) defines background capabilities,
optical defaults, temporary policy, resource limits and failure scope. Verify
appearance, interaction and resource cost in the real application on target devices.
