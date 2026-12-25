# Android integration

[简体中文](README.md)

Put a glass button over a scrolling list or add a draggable lens to a row of choices. Fluvetro works with Android Views and requires no Compose runtime. It supports API 23 and later. Live refraction needs API 33 or later, hardware acceleration and a visible backdrop. Otherwise the control uses the native appearance you supply. Create, update, draw and close bindings on the main thread.

| Goal | Use |
| --- | --- |
| Create a card or button | `GlassLayout`, a FrameLayout that manages the material's lifecycle |
| Add glass to an existing view | `GlassSurface`, a binding for your own view |
| Add a lens to equal-width choices | `GlassSelection`, a binding that preserves each child's click handler |

## Maven Central

For native Views, add only `fluvetro`. The React Native and Uni adapters also use the `fluvetro-controls` library. See [framework integration](../../doc/frameworks-EN.md).

Enable `mavenCentral()` in the project's dependency repositories and add
the dependency to your application module.

```kotlin
dependencies {
    implementation("io.github.sandroxy:fluvetro:1.0.0")
}
```

## Create a glass button

Start with two sibling branches in the same activity window. This example assumes you have already added `backgroundView` to the layout. Use the color behind any transparent pixels for `backgroundColor`. Supply your screen's current appearance and foreground colors, a native fallback drawable and a content view. Create and enable one `GlassSession` for related controls.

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

Add `surface` above the background. Keep it out of the subtree that it samples. Set its layout dimensions and leave room for the shadow and press animation. The hit area stays the same size. Call `backdrop.invalidate()` when the source changes, including changes to custom Canvas content. Multiple controls can share a `ViewBackdrop` and detach independently.

The complete [ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java) puts a button and a selector over the same backdrop. Pressing the button shifts the pattern. The selector switches between circles and stripes. Both controls share a session, pause when the page is hidden and resume when it returns.

### Live backgrounds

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

### Shape and color

`GlassLayout` lays out children like a standard FrameLayout.
Content is tinted with `GlassAppearance.contentColor`. Use
`surface.material().setPreserveContentColors(true)` for full-color photos and
badges. The optional fourth argument to `GlassAppearance` sets the ARGB tint
between the refracted backdrop and content. If omitted, it defaults to `0x66FAFAFA` in light mode or `0x66121212` in dark mode.
The default shape is a capsule. Equal width and height produce a circle. Use
`surface.material().setCornerRadius(radiusPixels)` for a uniformly rounded
rectangle, with a radius in actual pixels. Update `setAppearance`, the source's
base color and native fallback drawing together when effective appearance changes.

## Add glass to an existing view

Bind `GlassSurface` to the existing View. In its `draw` method, call `material.draw(canvas)` first. If it returns `false`, fall back to `super.draw(canvas)`. The `Content.draw` callback should draw only the text, icons or other foreground content. Calling the bound View's `draw()` from the callback would recurse.

## Add a horizontal selector

[ChoiceBar.java](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ChoiceBar.java) is a complete two-button control. See [ConsumerActivity](../../testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java) for its layout and lifecycle. The example below reuses the session and backdrop above. `showPattern` represents your app's response to a change. Add `bar` to the foreground layout.

```java
ChoiceBar bar = new ChoiceBar(activity, session, backdrop, appearance, 1, index -> {
    // Update the content behind the glass when the user changes the selection.
    showPattern(index);
    backgroundView.invalidate();
    backdrop.invalidate();
});
```

1. Add at least two equal-width children with a 4 dp inset around the group. Pass the number of children to `GlassSelection`. Its drawing callback draws only the text and icon in each child's local coordinates.
2. Call `syncSelection(initialIndex)` immediately after binding and update the native selected states and colors. The sample starts on the second item (index 1). Use the same method when restoring state. It does not trigger a click.
3. Accept a new choice in the child's native click handler and call `syncSelection(index)`. A valid drag release invokes that child's `performClick()` once. If the app declines the change, the lens returns to the last selection. Keep navigation in one handler.
4. Forward drawing, input and lifecycle events as shown below. During the return animation, users can grab the moving lens or start another drag on the selected item. In a vertically scrolling parent, set the constructor argument `allowVerticalScroll` to `true` to give vertical gestures to the parent.

### Choose a release policy

The example calls `selection.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE)` to let users drag out to cancel. Omit the call for the default `PREVIEW` behavior.

| Policy | Result on release |
| --- | --- |
| `PREVIEW` (default) | Commit the logical preview target even outside the control. |
| `INSIDE` | Commit that target inside the original control rectangle, including its 4 dp padding. Cancel outside. |
| `HIT_ITEM` | Commit the native child under the finger. Cancel in padding or outside. |

When a drag starts near the edge of an item, the finger may cross into the next item before the lens does.
The policy is evaluated on release. A drag can leave and return. The enlarged lens
does not expand the hit area. A disabled target, cancellation or a policy
change during a drag restores the selection without a click. Ordinary taps
and accessibility actions keep their native behavior.

Selection binding does not own native text layout. Preserve full content and
native drawing when long labels or large fonts require vertical reflow. The
binding rejects enhanced drawing for layouts that are not horizontal equal slots.
Do not truncate text solely to keep enhancement.

## Forward lifecycle and input events

Forward these events when binding `GlassSurface` or `GlassSelection` to a custom view. `GlassLayout` handles them for you.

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

If another page covers a view that still has `VISIBLE` status, call `setMaterialVisible(false)` and restore it to `true` when the page returns. Keep the binding during temporary detachment. Call `close()` when you discard it permanently.

To draw beyond the view's bounds, use `setOverflow(ancestor, viewport)` to replay the overflow in an ancestor's overlay. The ancestor and visible viewport limit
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

Check `status()` for the rendering result. Only `RENDERED` means enhanced drawing succeeded. Supply a native background, content and actions for the other cases.

| Status | What to check |
| --- | --- |
| `NOT_READY` | Check attachment, visibility, size and overlap with the backdrop. |
| `UNSUPPORTED` | Check the OS version, hardware acceleration, backdrop type and choice layout. |
| `DISABLED` | Check that the session and control are active. |
| `BUDGET_EXCEEDED` | Check how many surfaces are visible and how large they are. Controls can recover as space becomes available. |
| `POLICY_RESTRICTED` | Check battery saver, temperature, animation and accessibility settings. Wait for the restriction to clear. |
| `FAILED` | Inspect the session failure and keep the native control available. |
| `CLOSED` | The binding has been closed. Do not reuse it. |

Materials share a display-sized recording budget. Use
`material.setPriority(RecordingBudget.Priority.HIGH)` for primary actions or
`LOW` for secondary controls. The default is `NORMAL`. A held control takes
precedence. Waiting controls draw normally and are reconsidered automatically
when space becomes available.

Reuse the session when a hidden page returns. Call `session.close()` when its owner is destroyed. `setEnabled(false)` releases enhanced resources. Re-enabling
reassesses conditions without clearing a failure lock. Do not create one session
per control to bypass the total budget, or recreate a session to retry rendering
failures automatically. UI owners with genuinely independent lifetimes may use
independent sessions.
Inspect `session.failure()` and `session.failureCause()` for details. A failed session does not retry automatically.

The [material contract](../../doc/materials.md) defines background capabilities,
optical defaults, temporary policy, resource limits and failure scope. Verify
appearance, interaction and resource cost in the real application on target devices.

## Local dependency

Keep the dependency declaration above. Install JDK 17 and Android SDK 36. Configure `ANDROID_HOME` or this directory's ignored `local.properties`. Run the following command from the repository root to create a local Maven repository.

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
```

Set the consumer's `fluvetroRepository` Gradle property to the absolute path of `native/android/build/repository`. In the consumer's settings, use `exclusiveContent` to resolve Fluvetro from this directory.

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
