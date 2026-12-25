# Fluvetro distribution

Match `fluvetroVersion` in `native/android/gradle.properties` to the npm version in `react-native/package.json`. Update versioned dependency examples and both changelogs. Review the [consumer documentation](DEVELOPMENT.md#review-the-guides) and [release policy](release-policy.json) before freezing the source commit. Reserve a new version for new package bytes. Never move an existing release tag or overwrite a published package to update its documentation.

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

## Prepare the accepted release locally

Check the signer, receipt and public destinations. Use an annotated tag named
exactly `<major>.<minor>.<patch>` at the accepted commit. If the tag already
exists, verify its target and reuse it. Pushing the tag makes this version
available through Swift Package Manager. Never move a published tag.

Set `CANDIDATE` and `ACCEPTANCE` to the absolute paths of the frozen manifest
and its accepted receipt. Keep the trusted key and fingerprint from acceptance.
Run the tools from the updated default branch with the tag available locally.
They read the tagged Git objects even if the branch has advanced.

Build the standalone static XCFramework from the native Swift files in
`native/ios/Sources/Fluvetro` at the tag. Keep the ZIP and its adjacent
`build.json` together. This is a separate binary distribution of the tagged
code. The original candidate and receipt cover the source package. Verify
the binary independently before uploading it.

```sh
export FLUVETRO_SIGNING_FINGERPRINT="$GPG_FINGERPRINT"
VERSION=$(python3 -c 'import json, sys; print(json.load(open(sys.argv[1]))["version"])' "$CANDIDATE")
XCFRAMEWORK=$(python3 -B scripts/build-xcframework.py --version "$VERSION")
python3 -B scripts/publish-accepted.py \
  --candidate "$CANDIDATE" --acceptance "$ACCEPTANCE" \
  --channel github --xcframework "$XCFRAMEWORK"
```

The handoff checks all six frozen archives, automated and device results,
Maven signatures, the tagged source tree and the binary build record. The
`github` command prints the index digest and stages eight attachments in
`.build/publication/<candidate-id>-<index-digest-prefix>/`. Keep this directory
and the reviewed digest for the public download check. For `maven`, `npm` and
`uniapp`, omit `--xcframework`. These commands only print local instructions.
Exercise the release checks with simulated service responses after changing
the tools.

```sh
python3 -B scripts/test-release.py --candidate "$CANDIDATE" \
  --acceptance "$ACCEPTANCE" --xcframework "$XCFRAMEWORK"
```

## Publish only after acceptance and explicit authorization

Confirm each destination separately. All three [workflows](https://github.com/sandroxy/fluvetro/actions)
are manual. Choose the default branch in **Run workflow** and supply the plain
version. No workflow rebuilds the library. When resuming, inspect each public
destination first. Skip completed steps and stop on conflicting bytes.

### 1. GitHub Release

In [Releases](https://github.com/sandroxy/fluvetro/releases), choose the existing
tag. Write a concise title and describe the changes for consumers. Link to
the changelog and integration guides. Check that the release can accept
additional assets after publication for the Android mirror step. If releases
are immutable, resolve the upload order before publishing.

Attach only the files printed by `--channel github`.

| Attachment | Verification |
| --- | --- |
| `fluvetro-<version>.xcframework.zip` | SHA-256 in the native index |
| `fluvetro-react-native-<version>.tgz` | Original npm tarball with a public filename and matching `.sha256` |
| `fluvetro-uniapp-<version>.zip` and `fluvetro-uniapp-legacy-<version>.zip` | Original archives with one `.sha256` each |
| `fluvetro-native-<version>.json` | Compare with the locally reviewed index digest |

The index binds the commit and source digest, the XCFramework build, both
Android libraries, all ten Maven payloads and the adapter archives. Check
the XCFramework independently in a consumer that links no Swift package.
Keep the local Maven repository, Swift source archive, Central upload ZIP,
binary build record, candidate, receipt and test evidence private. Compare
the public downloads with the staged files.

### 2. Maven Central

Run the local command with `--channel maven` and check Usage Center as described
above. Submit the displayed signed Central ZIP in user-managed mode as
`fluvetro-<version>`. After validation and authorization, publish both modules.
Verify public bytes and signatures against the accepted bundle. In a clean
consumer resolve `io.github.sandroxy:fluvetro` alone and
`io.github.sandroxy:fluvetro-controls` with its transitive core at that version.

### 3. Android mirrors

Once both artifacts are available on Central, rehearse the final twelve
attachments locally. Set `PREPARED` to the eight-file staging directory
and `REVIEW` to a new directory.

```sh
python3 -B scripts/verify-release.py --version "$VERSION" --channel android \
  --prepared "$PREPARED" --directory "$REVIEW"
```

Use the verifier's `--distribution` mode with the index in `REVIEW` and
the digest from the handoff. Exercise the Swift package and standalone
XCFramework separately. Verify Android and the affected adapters. This
rehearsal does not establish that the public mirrors are available.

After authorization, run **Mirror Android AAR**. It checks the stable release, tagged inputs,
checksums and both Central downloads, then appends two AARs and their
`.sha256` files. Any existing mirror filename stops the run. After an
interruption, verify the files already present and recover only missing
attachments from verified Central bytes. Never replace published assets.

### 4. React Native on npm

Run the local command with `--channel npm`. Check that the GitHub tarball and
the AAR mirrors match the accepted files and that the npm version is unused.

- **First publication** — Log in interactively with permission to publish under
  `@sandrox`. Run the printed `npm publish` command and complete two-factor
  authentication. It uses the accepted `sandrox-fluvetro-<version>.tgz` with
  public access and lifecycle scripts disabled. The source directory stays
  private. The tarball includes the UIKit core and licenses.
- **Updates** — When the first automated update is ready, configure
  [Trusted Publishing](https://docs.npmjs.com/trusted-publishers/) on
  `@sandrox/fluvetro` for owner `sandroxy`, repository `fluvetro`, workflow
  `publish-npm.yml` and no environment. Allow direct `npm publish`. A new
  connection needs its first successful publish within two days or it expires.
  Run **Publish npm** for the new version. It requires an existing public
  package, checks the version against the registry, validates the release
  tarball against the tag and uses OIDC without a stored npm token.

Download the published tarball and compare its SHA-256 with the local command's
output. Never publish a placeholder, repack the adapter or publish a version twice.

### 5. Uni marketplace and public verification

Run the local verification command with `--channel uniapp` and retain the two ZIP digests. In the verifier repository, set `CANDIDATE` to the absolute path of the accepted manifest. Prepare the fixed classic UTS consumer if needed, then switch it to upload mode.

```sh
verification/fluvetro/stage.sh --candidate "$CANDIDATE" uniapp-uts
python3 -B verification/platforms/uniapp/workspace.py market-upload fluvetro uts --candidate "$CANDIDATE"
```

Open the printed `fluvetro-uts` project in HBuilderX. Compare `uni_modules/Sandrox-Fluvetro` with the accepted UTS ZIP before editing the listing. Check the publisher, plugin ID and version. Right-click **the module** and choose [发布到插件市场](https://uniapp.dcloud.net.cn/plugin/publish.html). Keep the host private. Classic nvue and x Vapor share one listing. The legacy ZIP is a separate offline download.

Use the packaged listing by default. If the listing needs editorial corrections after freeze, review the [marketplace guide](uni/uts/readme.md), [Uni changelog](uni/changelog.md) and the `metadata.description` for UTS in [packaging.gradle](uni/packaging.gradle) against the tagged API. Apply only these approved presentation changes in HBuilderX. Compare the resulting files with the original ZIP and review the text diff. Stop if any code, libraries, notices, installation settings, platform declarations, identity or version differ. Preserve the original ZIP, signatures and acceptance receipt. The listing review is separate from archive verification.

Run **Verify UniApp Release Assets** with `version`, `uts_sha256` and `legacy_sha256` from the local command. That workflow verifies the GitHub ZIPs and embedded libraries. Once the listing is public, follow the Fluvetro instructions in the verifier repository for `market-import` and `market-verify` in both `uts` and `x`. Check the downloaded module, review marketplace changes to displayed metadata and test each page. Only then direct installation instructions to the marketplace.

Reinstall from the public channels without local substitutions. Record the
stable version in the verifier only after public acceptance. Pin the native
index, both AARs, XCFramework, RN tarball and both Uni archives by their
release URLs, sizes and accepted SHA-256 values. The verifier obtains the
Swift package from the tag and the other Maven payloads from Central.
