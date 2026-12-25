# Fluvetro distribution

The Gradle version in `native/android/gradle.properties` and the npm version in
`react-native/package.json` must agree. Update the integration examples, package
notes and changelog with the same version. Check [development requirements](DEVELOPMENT.md)
and [release policy](release-policy.json) before freezing the source commit.

## Build locally

Use a clean checkout, Python 3.11+, JDK 17, the Android SDK, Xcode 26 or later,
Node with npm, and the DCloud 5.26 classic offline SDKs for both platforms.
`CLASSIC_ANDROID` contains `SDK/libs/uniapp-v8-release.aar`.
`CLASSIC_IOS` contains `SDK/inc` and `SDK/Libs/DCUniBase.framework`.
Keep these SDKs and signing material outside the checkout.

```sh
python3 -B scripts/prepare-release.py \
  --classic-sdk "$CLASSIC_ANDROID" --classic-ios-sdk "$CLASSIC_IOS" --rehearsal
```

This builds the local Maven repository, Swift package archive, npm tarball and
two Uni archives (legacy and the shared UTS module). The output under `.build/releases/<candidate-id>` includes a
manifest with the Git commit, byte counts, SHA-256 digests and required checks.
The rehearsal is unsigned and ineligible for acceptance. No command in the
producer uploads artifacts, creates tags or edits the remote repository.

## Android publication contents

Publish the two modules in a single deployment. Each module supplies an AAR, POM,
Gradle module metadata, sources JAR and Javadoc JAR. The Java libraries use the
JDK 17 standard doclet with the release compiler's sources and classpath. Keep
the search indexes, type and member pages, navigation, legal notices and Gradle
documentation variants when changing the toolchain.

Each payload has MD5, SHA-1 and SHA-256 sidecars and one detached signature in
the signed bundle. Signatures have no sidecars. This gives 25 files per module.
SHA-512 values embedded in Gradle metadata are independent of the sidecars.
Keep frozen archives intact, including the SHA-512 sidecars in 1.0.0.

Before submission, select the organization that owns `io.github.sandroxy` in
[Central Portal](https://central.sonatype.com/publishing). Review the reported
file count, uncompressed bytes and ZIP size alongside the monthly file, size
and release allowances in Usage Center. Account for other plugins published by
the same organization. Review
[Central's requirements](https://central.sonatype.org/publish/requirements/)
when changing the inventory. A published version always uses the files and
acceptance receipt from its original freeze.

## Freeze a candidate

Confirm the public coordinates and tag are available. After authorization to
sign, use the same command with `--signing-fingerprint "$GPG_FINGERPRINT"` in
place of `--rehearsal`. The key must be available to GnuPG and its public key
must be discoverable by Maven Central. This also builds a signed Central bundle.
Use the full fingerprint. Validate the detached signatures against the intended
release identity. Keep the candidate directory intact. A rebuild with different
bytes needs separate verification.

Pass the absolute path to `candidate.json` to the independent verifier in
[integrated-plugins](https://github.com/sandroxy/integrated-plugins/blob/master/verification/fluvetro/README.md).
Make the trusted public key available to the verifier and set
`FLUVETRO_SIGNING_FINGERPRINT` to the independently confirmed fingerprint.
Run the automatic targets and review each device target in the policy, including
both RN architectures and both OSes in each Uni mode. Retain the verifier receipt
bound to the exact candidate, source commit and artifact set. A local source
gallery, an unsigned rehearsal or a successful compile alone cannot establish acceptance.

## Publish only after acceptance and explicit authorization

1. Check the receipt and signer, prepare release notes, and point the annotated
   version tag at the accepted commit. Swift Package Manager uses this repository
   and the plain semantic version tag.
2. Submit the signed Central bundle and confirm that both Maven modules resolve
   in a clean consumer. See the [Central requirements](https://central.sonatype.org/publish/requirements/).
3. Publish the accepted `sandrox-fluvetro-<version>.tgz` to npm with public
   access. Keep the source directory private. The prepared tarball includes the
   UIKit core and license files.
4. Submit the contents of `fluvetro-uniapp-<version>.zip` as the single
   `Sandrox-Fluvetro` module for classic nvue and uni-app x on
   [DCloud](https://uniapp.dcloud.net.cn/plugin/publish.html). Check both
   platform declarations, listing, examples and imported files in each host.
   Distribute the legacy native plugin as a separate download.
5. Publish the reviewed archives and hashes with the GitHub release. Reinstall
   from public channels before recording a stable version in the verifier.
   Do not repack accepted files or substitute locally built dependencies when
   testing the published version.
