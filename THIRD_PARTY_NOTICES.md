# Third-party notices

Fluvetro's original code is licensed under [Apache-2.0](https://github.com/sandroxy/fluvetro/blob/1.0.0/LICENSE). See the [copyright and attribution notice](https://github.com/sandroxy/fluvetro/blob/1.0.0/NOTICE). The accompanying files are named `LICENSE` and `NOTICE`. In Android AARs they appear as `LICENSE.txt` and `NOTICE.txt` under the module's `META-INF` directory in `classes.jar`.

Fluvetro links here point to the [original release](https://github.com/sandroxy/fluvetro/tree/1.0.0) so you can follow them outside a source checkout. For subsequent changes, select the tag corresponding to your installed package.

## AndroidLiquidGlass and the native port

The four optical programs, compositing recipe and motion parameters derive from
[Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass/tree/eb4a0ea2e17542ea28c2e71088f7dd9acf77aad5),
commit `eb4a0ea2e17542ea28c2e71088f7dd9acf77aad5`, copyright 2025 Kyant, under
Apache 2.0. The Java renderer, analytic springs and lifecycle code derive from Osservio,
commit `c1a33edfcc0b03c08136f2b646e355d7c3de9fcf`, copyright 2026 SandroX,
also under Apache 2.0. The [native source manifest](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/android/vendor/backdrop/native-source.json)
lists the Osservio repository and the original file hashes.

The [source record](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/android/vendor/backdrop/README.md) describes exact
inputs and modifications. The upstream
[license](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/android/fluvetro/src/main/resources/META-INF/fluvetro/backdrop-LICENSE.txt)
and [modification notice](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/android/fluvetro/src/main/resources/META-INF/fluvetro/backdrop-NOTICE.txt)
are packaged with the AAR. This source subset adds no Compose, Kotlin, coroutine,
JNI or third-party graphics runtime dependency.

The iOS selector adapts the same dispersion, directional highlight,
interactive illumination and spring equations in
[SelectionInk.swift](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/ios/Sources/Fluvetro/SelectionInk.swift) and
[SelectionMotion.swift](https://github.com/sandroxy/fluvetro/blob/1.0.0/native/ios/Sources/Fluvetro/SelectionMotion.swift).
The Metal program samples the inset panel and the coverage of text and icons
with separate weights for each color channel. It approximates blurred edge
shadows using distance to the rounded outline. UIKit supplies the live
backdrop. The Swift springs operate in points and slot coordinates.

## Gradle Wrapper

The wrapper scripts and `gradle-wrapper.jar` under `native/android/` come from
Gradle 8.14.5 under Apache 2.0. Original script headers and the
[license](https://github.com/sandroxy/fluvetro/blob/1.0.0/licenses/Gradle-Apache-2.0.txt) are retained. The Gradle distribution has
a pinned checksum and is downloaded separately. The wrapper is development
tooling and is not included in the library AAR.

## AndroidX annotations and tests

AndroidX annotations 1.9.1 are a pinned compile-only input for API isolation.
They are not embedded or declared as a runtime dependency. AndroidX Test runner
1.7.0, test JUnit extensions 1.3.0 and JUnit 4.13.2 are test-only inputs, not SDK
runtime components. AndroidX uses Apache 2.0 and JUnit 4 uses EPL 1.0.
