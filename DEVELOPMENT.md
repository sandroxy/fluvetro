# Development

Read [AGENTS.md](AGENTS.md) before changing the project. Native implementations,
public contracts, packaging, regression tests and source attribution belong here.
Application acceptance and framework adapters do not determine the native API.
Internal plans and device evidence belong in ignored `doc/dev/`.

## Build inputs

Use JDK 17 and Android SDK 36. Set `ANDROID_HOME` or use the ignored
`native/android/local.properties`. The wrapper pins Gradle 8.14.5 with a checksum;
AGP is pinned at 8.12.3. Java compiler and Android lint warnings fail their checks.
The AGP update-notification detector is excluded because toolchain upgrades are
deliberate, separately validated changes. Correctness checks remain enabled.

From the repository root:

```sh
native/android/gradlew -p native/android :fluvetro:testDebugUnitTest :fluvetro:lintDebug :fluvetro:assembleRelease
native/android/gradlew -p native/android :fluvetro:assembleDebugAndroidTest \
  :fluvetro-controls:assembleDebugAndroidTest :fluvetro-controls:lintDebug
```

Unit tests cover shader fingerprints, analytic motion, cancellation, ordinary
press without a selector, and admission of simultaneous controls across display
sizes. Include a bottom navigation bar and a separate selector at the same time
when changing the recording estimates. Unit tests do not render GPU pixels.
Instrumentation compilation is distinct from executing instrumentation.

## UIKit checks

Use Xcode 26 or later and the root Swift package. Run
`xcodebuild -scheme Fluvetro -destination "platform=iOS Simulator,id=$SIMULATOR_UDID" -parallel-testing-enabled NO test`
with an available simulator. Exercise the UIKit consumer on a device with system
glass as well. Check attachment, content, gesture reversal, disabled feedback,
reflow, system preferences and return from the background.

## Native window tests

Reuse an existing Android emulator or a designated test device; set an explicit
serial so tests cannot install on another connected device:

```sh
ANDROID_SERIAL=DEVICE_ID native/android/gradlew -p native/android \
  :fluvetro:connectedDebugAndroidTest :fluvetro-controls:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.experimental.testOptions.uninstallIncompatibleApks=false
```

The runner uses the shell to launch the test window and waits for a resumed
Activity with focus. This supports devices that restrict background starts.
Only the test APKs contain these Activities. The manifests require callers to
hold the shell's `android.permission.DUMP` permission. The test APK owns its
surfaces and synthetic background and has no application business data. Tests exercise independent subscriptions, still/moving/changing
sources, temporary removal, native selection, policy recovery, session failure
and native fallback. API-33 tests require an admitted hardware window; they do
not treat fallback as a pass. They do not establish physical touch latency,
energy use or acceptance in another application. Keep emulator and physical
device results separate. Remove only task-owned disposable test artifacts after
their purpose ends, preserving useful failure evidence and active build inputs.

PixelCopy tests compare actual light/dark window pixels for changing sources,
moving surfaces, static reuse and fresh versus cached press compositions. They
also exercise partial shader initialization and deferred native-ripple disposal.
The texture and independent-surface tests use an opaque cover to distinguish
recorded pixels from a transparent fallback. Test delayed first buffers,
unrelated layers in long lists, secure windows, movement and source withdrawal.
Keep the window tests for contention during drag, a waiter returning to glass
after release, and ordinary backgrounding distinct from low-memory failures.
These are regression checks, not comparison against a real application's visual
baseline or an endorsement of every shape and background combination.

## Independent binary consumer

Create the local Maven repository, then consume its AAR in a separate Gradle
build with no source-project substitution:

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
native/android/gradlew -p testing/android-consumer \
  -PfluvetroRepository=/absolute/path/to/local/repository \
  -PfluvetroVersion=0.1.0-SNAPSHOT verifyBinaryInput assembleRelease lintRelease
```

Use the version from `native/android/gradle.properties`. The first command creates
local outputs only; the consumer never rebuilds or imports library sources.
`verifyBinaryInput` checks the single runtime dependency, namespace isolation,
packaged notices and API-boundary rules, recording the resolved AAR's SHA-256.
The release build enables R8 and resource shrinking. The consumer uses a
standalone ordinary surface, a native background and its own appearance.
Do not replace this binary check with an included source project.

These commands do not install the consumer, publish a release or establish
production readiness. Public distribution requires an explicit release workflow,
source/artifact identity, consumer acceptance and separate authorization.

## Framework consumers

The optional controls AAR depends on the core. Framework runtimes belong in
the consumer. The controls tests compare native and adapted window pixels,
exercise source registration and failure ownership, and check native input,
inactive pages, invalid configuration and text reflow. Verify opt-in recording
per control, native provider replacement and late registration failures. Confirm
that priority and availability changes preserve native input.

Run `NativeFallbackTest` on API 23–32 to exercise the ordinary window on an
older OS. On API 33+ it launches a software-rendered window to check the same
native drawing, selection, click and recording-budget behavior. Report the two
environments separately.

Use the [integration commands](doc/frameworks-EN.md) to prepare local packages.
The Android version in `gradle.properties` and the npm package version must agree.
Consume the packed npm archive with the local Maven repository in a separate
app. Check TypeScript, Codegen, autolinking, Android compilation and minified
startup. On iOS, check the podspec and compare the packaged Swift sources to
the native target. Verify events and view reuse on device using a bundled JS
entry. Exercise each supported RN architecture separately.

Build the classic `app-nvue` example once per mode with one plugin installed at
a time. For UTS and uni-app x, inspect the generated registrations and compile
the emitted Kotlin and Swift against the matching SDKs and native packages.
On iOS, verify the embedded framework and its target platform. Only classic
UTS registers the UIKit component. Vapor binds the control through the
native-view element. Verify the
actual component events in the page. A native test host can isolate View
behavior but cannot prove page layout, element ownership or JS delivery.

Check that each entry in the exported Android `config.json` names a class
present in the generated Kotlin. Classic UTS should declare both nvue
components. Vapor should expose the native-view bindings without registering
classic components. HBuilderX can discover component names before conditional
compilation removes their implementations. Keep the two source sets separate
even when a local offline template ignores unused registration metadata.

## Optical and experience comparisons

The pinned native source and upstream programs are identified in the
[source record](native/android/vendor/backdrop/README.md). Preserve its shader
expressions, uniform inputs, Paint alpha, blend order, pixel/dp distinctions,
rounding and analytic spring defaults. Source hash equality alone does not prove
output equality. API isolation and unchanged RuntimeShader instance counts do
not prove that a driver will avoid first-interaction pipeline compilation.

Real-scene comparison separately covers light/dark first display and press,
continuous and reversed motion, source-only changes, surface-only movement,
simultaneous changes, complete rest, cancellation and release/restoration. A
capsule consumer cannot establish every geometry; include circular and small
rounded-rectangle surfaces as those real scenarios are integrated. Check large
fonts, full labels, native input/focus/disabled state, scroll arbitration,
temporary reuse and appearance ownership.

Compare distributions and resource trends under the same device, artifact and
workload conditions, after characterizing measurement variability. Existing
historical performance results remain bound to their original artifacts and
rules. Do not lower visual quality, modify spring parameters or change a metric
just to eliminate a small threshold deviation. Wrong commits, recursion,
unbounded allocation, leaks, retry loops and false success remain correctness
failures.

Compile, unit, emulator, physical-device, actual-application and manual experience
results are separate claims. Keep transient reports and investigation in the
ignored evidence directory; consumer guides describe actual behavior rather
than development progress.
