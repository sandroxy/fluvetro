# Development

Read [AGENTS.md](AGENTS.md) before changing the project. Native implementations,
public contracts, packaging, regression tests and source attribution belong here.
Application acceptance and framework adapters do not determine the native API.
Internal plans and device evidence belong in ignored `doc/dev/`.

## Build inputs

Use JDK 17 and Android SDK 36. Set `ANDROID_HOME` or use the ignored
`native/android/local.properties`. The wrapper verifies the Gradle 8.14.5 distribution against a pinned checksum. The build uses Android Gradle Plugin (AGP) 8.12.3. Java compiler and Android lint warnings fail their checks.
The AGP update-notification detector is excluded because toolchain upgrades are
deliberate, separately validated changes. Correctness checks remain enabled.

Run the unit tests, lint checks and builds from the repository root.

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

Reuse an existing Android emulator or a designated test device. Set `ANDROID_SERIAL` to its serial number to keep the test APKs off other connected devices.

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
and native fallback. The API 33 rendering tests require a hardware-accelerated window that meets the session's rendering requirements. Fallback fails those tests. They do not establish physical touch latency,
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

Create a local Maven repository and test its AAR in a separate Gradle build. Keep source substitution disabled.

```sh
native/android/gradlew -p native/android :fluvetro:publishReleasePublicationToLocalArtifactsRepository
native/android/gradlew -p testing/android-consumer \
  -PfluvetroRepository="$PWD/native/android/build/repository" \
  -PfluvetroVersion="$(sed -n 's/^fluvetroVersion=//p' native/android/gradle.properties)" verifyBinaryInput assembleRelease lintRelease
```

Use the version from `native/android/gradle.properties`. The first command writes only to local build directories. The consumer never rebuilds or imports library sources.
`verifyBinaryInput` checks the single runtime dependency, namespace isolation,
packaged notices and API-boundary rules, recording the resolved AAR's SHA-256.
The release build enables R8 and resource shrinking. The [consumer](testing/android-consumer/src/main/java/com/sandrox/fluvetro/consumer/ConsumerActivity.java) shares a patterned background and session between a button and a two-choice bar. Verify the initial selection (Stripes), tap Circles, switch back by dragging, and release outside to cancel. Rotate the device to check restoration. Repeat on a device without live refraction using the native buttons.
Do not replace this binary check with an included source project.

These commands do not install the consumer, publish a release or establish
production readiness. Public distribution requires an explicit release workflow,
source/artifact identity, consumer acceptance and separate authorization.

## Framework consumers

### Build local packages

Run the following commands from the repository root. The Android and npm versions must agree. For a source build use JDK 17 and Android SDK 36. The iOS adapters also require macOS and Xcode 26 or later. Install CocoaPods for React Native.

**React Native**

```sh
native/android/gradlew -p native/android prepareReactNative
npm pack ./native/android/build/react-native --ignore-scripts --pack-destination native/android/build
```

Install the resulting `sandrox-fluvetro-*.tgz` in a separate app. Use the [exclusive local repository](native/android/README-EN.md#local-dependency) for both Android libraries. Local tarball names follow npm's naming convention. The matching GitHub attachment is named `fluvetro-react-native-<version>.tgz`.

**Uni**

Choose the task for the package. Both commands default to Android only. For legacy, set `CLASSIC_ANDROID` to the directory containing `SDK/libs/uniapp-v8-release.aar`.

```sh
native/android/gradlew -p native/android prepareUniUts
native/android/gradlew -p native/android prepareUniLegacy -PclassicSdk="$CLASSIC_ANDROID"
```

For an iOS device build, append `-PiosSdk=iphoneos` to the chosen command. For legacy also append `-PclassicIosSdk="$CLASSIC_IOS"` with a directory containing `SDK/inc` and `SDK/Libs/DCUniBase.framework`. Embed and sign the resulting arm64 dynamic `Fluvetro.framework` in the app. Its deployment target is iOS 13. The classic 5.26 offline runtime includes `DCloudUTSExtAPI.framework` built for iOS 15. The shared UTS module declares iOS 15 for both hosts.

For a simulator build use `-PiosSdk=iphonesimulator`. With the 5.26 offline SDKs the classic modes default to x86_64. For Vapor add `-PiosSimulatorArch=arm64`. Match the runtime and host architecture. Regenerate and replace the module whenever you change the destination.

Under `native/android/build/uni/`, `uts/Sandrox-Fluvetro` serves classic UTS and x. The compiler picks the entry point by project type. The separate native plugin lives in `legacy/Sandrox-Fluvetro`. See [framework integration](doc/frameworks-EN.md) for installation and pages.

### Check the adapters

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

For React Native check TypeScript, Codegen, autolinking, Android compilation and startup after minification. On iOS, check the podspec and compare the packaged Swift sources to
the native target. Verify events and view reuse on device using a bundled JS
entry. Exercise each supported RN architecture separately.

Build the classic `app-nvue` example once per mode with one plugin installed at
a time. Use the same unmodified UTS archive for classic and uni-app x. Compile
the emitted Kotlin and Swift against the matching SDKs. On iOS, verify the
embedded framework and its target platform. Exercise layout, element ownership,
page events and cleanup in the actual runtime.

In classic UTS, the easycom roots register the nvue components on first load.
Vapor must expose only the native-view bindings. Check both platforms for
stray component registrations in the generated manifests. HBuilderX can scan
`utssdk` component names before applying conditional compilation. Keep the
nvue templates under `components/` and verify the offline projects without
injecting registrations or editing compiler output.

## Optical and experience comparisons

The pinned native source and upstream programs are identified in the
[source record](native/android/vendor/backdrop/README.md). Preserve its shader
expressions, uniform inputs, Paint alpha, blend order, pixel/dp distinctions,
rounding and analytic spring defaults. Source hash equality alone does not prove
output equality. API isolation and unchanged RuntimeShader instance counts do
not prove that a driver will avoid first-interaction pipeline compilation.

Compare the first frame and press response in light and dark modes. Test continuous motion, reversals, rest, cancellation, release and restoration. Move the background and the glass separately, then together. Include circles and small rounded rectangles alongside capsules. Check large fonts, complete labels, input, focus, disabled states, scrolling, view reuse and changes to the app's theme.

Compare distributions and resource trends under the same device, artifact and
workload conditions, after characterizing measurement variability. Existing
historical performance results remain bound to their original artifacts and
rules. Do not lower visual quality, modify spring parameters or change a metric
just to eliminate a small threshold deviation. Unintended selections, recursion,
unbounded allocation, leaks, retry loops and false success remain correctness
failures.

Report compilation, unit tests, emulator runs, device runs, app acceptance and manual observations separately. Keep investigation notes and transient results in the ignored evidence directory.

## Review the guides

Read each installable package on its own. Check the first example against the exported API, including initial state, updates, teardown and the fallback visible on older devices. Read the Chinese and English guides independently. Compare their examples, units, defaults and limitations. Check relative links from the archive root as well as from the repository. Keep integration instructions in the guides and version history in the changelogs.
