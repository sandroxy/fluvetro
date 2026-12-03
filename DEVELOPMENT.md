# Development

Read [AGENTS.md](AGENTS.md) before changing the project. Android implementation,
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
native/android/gradlew -p native/android :fluvetro:assembleDebugAndroidTest
```

Unit tests cover shader fingerprints, analytic motion, cancellation, ordinary
press without a selector, and logical resource admission. They do not render GPU
pixels. Instrumentation compilation is distinct from executing instrumentation.

## Native window tests

Reuse an existing Android emulator or a designated test device; set an explicit
serial so tests cannot install on another connected device:

```sh
ANDROID_SERIAL=DEVICE_ID native/android/gradlew -p native/android :fluvetro:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.experimental.testOptions.uninstallIncompatibleApks=false
```

The test APK owns its surfaces and synthetic background; it has no application
business data. Tests exercise independent subscriptions, still/moving/changing
sources, temporary removal, native selection, policy recovery, session failure
and native fallback. API-33 tests require an admitted hardware window; they do
not treat fallback as a pass. They do not establish physical touch latency,
energy use or acceptance in another application. Keep emulator and physical
device results separate. Remove only task-owned disposable test artifacts after
their purpose ends, preserving useful failure evidence and active build inputs.

PixelCopy tests compare actual light/dark window pixels for changing sources,
moving surfaces, static reuse and fresh versus cached press compositions. They
also exercise partial shader initialization and deferred native-ripple disposal.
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
The release build enables R8 and resource shrinking. The consumer has an ordinary
surface, with no selected item, bottom bar, application theme or Osservio input.
Do not replace this binary check with an included source project.

These commands do not install the consumer, publish a release or establish
production readiness. Public distribution requires an explicit release workflow,
source/artifact identity, consumer acceptance and separate authorization.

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
