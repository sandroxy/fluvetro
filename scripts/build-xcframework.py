#!/usr/bin/env python3
"""Archive only the native Swift target from an annotated Fluvetro release."""
import argparse
import os
from pathlib import Path
import plistlib
import subprocess
import tempfile
import zipfile

from release_assets import NOTICES, ROOT, Release, json_bytes, require, sha256, subtree


def xcrun(*args, cwd=None):
    return subprocess.check_output(["xcrun", *args], cwd=cwd, text=True,
                                   env=dict(os.environ, ZERO_AR_DATE="1")).strip()


def framework(root, sdk, architectures, sources, version):
    simulator = sdk == "iphonesimulator"
    sdk_path = xcrun("--sdk", sdk, "--show-sdk-path")
    bundle = root / sdk / "Fluvetro.framework"
    modules = bundle / "Modules/Fluvetro.swiftmodule"
    modules.mkdir(parents=True)
    headers = bundle / "Headers"
    headers.mkdir()
    binaries = []
    interfaces = []
    for arch in architectures:
        triple = arch + "-apple-ios"
        suffix = "-simulator" if simulator else ""
        deployment = "14.0" if simulator and arch == "arm64" else "13.0"
        work = root / sdk / arch
        work.mkdir()
        name = triple + suffix
        header = work / "Fluvetro-Swift.h"
        binary = work / "libFluvetro.a"
        # Publish the portable Swift interface, never the compiler-specific module cache.
        xcrun("--sdk", sdk, "swiftc", "-target", triple + deployment + suffix, "-sdk", sdk_path,
              "-module-name", "Fluvetro", "-parse-as-library", "-swift-version", "5",
              "-O", "-whole-module-optimization", "-enable-library-evolution",
              "-file-prefix-map", f"{root}=.", "-emit-library", "-static", "-o", binary,
              "-emit-module", "-emit-module-path", work / "Fluvetro.swiftmodule",
              "-emit-module-interface-path", work / "Fluvetro.swiftinterface",
              "-emit-objc-header-path", header, *sources, cwd=root)
        for ext in ("swiftinterface", "swiftdoc"):
            (modules / f"{name}.{ext}").write_bytes((work / f"Fluvetro.{ext}").read_bytes())
        interfaces.append(f"#if defined(__{arch}__)\n{header.read_text()}\n#endif\n")
        binaries.append(binary)
    (headers / "Fluvetro-Swift.h").write_text("".join(interfaces))
    (bundle / "Modules/module.modulemap").write_text(
        'framework module Fluvetro {\n  header "Fluvetro-Swift.h"\n  export *\n}\n')
    # Only simulator slices can share an archive. Device arm64 has a different ABI.
    xcrun("lipo", "-create", *binaries, "-output", bundle / "Fluvetro")
    require(set(xcrun("lipo", "-archs", bundle / "Fluvetro").split()) == set(architectures),
            f"Unexpected {sdk} architectures")
    info = dict(CFBundleExecutable="Fluvetro", CFBundleName="Fluvetro", CFBundlePackageType="FMWK",
                CFBundleIdentifier="io.github.sandroxy.fluvetro", CFBundleShortVersionString=version,
                CFBundleVersion="1", MinimumOSVersion="13.0", CFBundleInfoDictionaryVersion="6.0",
                CFBundleSupportedPlatforms=["iPhoneSimulator" if simulator else "iPhoneOS"])
    (bundle / "Info.plist").write_bytes(plistlib.dumps(info))
    return bundle


def build(release, work):
    sources = subtree(release.source, "native/ios/Sources/Fluvetro/")
    require(sources and all(name.endswith(".swift") and "/" not in name for name in sources),
            "Review the native target's source inventory")
    for name, data in sources.items():
        (work / name).write_bytes(data)
    device = framework(work, "iphoneos", ["arm64"], sorted(sources), release.version)
    simulator = framework(work, "iphonesimulator", ["arm64", "x86_64"], sorted(sources), release.version)
    product = work / "Fluvetro.xcframework"
    xcrun("xcodebuild", "-create-xcframework", "-framework", device, "-framework", simulator,
          "-output", product)
    entries = {name: release.source[name] for name in NOTICES}
    for path in sorted(product.rglob("*")):
        require(not path.is_symlink(), f"Unexpected link {path.name}")
        if path.is_file():
            entries[path.relative_to(work).as_posix()] = path.read_bytes()
    archive = work / f"fluvetro-{release.version}.xcframework.zip"
    with zipfile.ZipFile(archive, "x") as output:
        for name, data in sorted(entries.items()):
            require(b"/Users/" not in data and str(work).encode() not in data, f"Local path in {name}")
            info = zipfile.ZipInfo(name)
            info.external_attr = 0o100644 << 16
            output.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED)
    return archive


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True)
    release = Release(parser.parse_args().version)
    directory = ROOT / ".build/xcframework"
    directory.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=directory) as temporary:
        work = Path(temporary)
        archive = build(release, work)
        digest = sha256(archive.read_bytes())
        output = directory / f"{release.version}-{digest[:12]}"
        proof = dict(commit=release.commit, version=release.version, sha256=digest,
                     xcode=xcrun("xcodebuild", "-version"), sdk=xcrun("--sdk", "iphoneos", "--show-sdk-version"),
                     builderSha256=sha256(Path(__file__).read_bytes()))
        staged = work / "delivery"
        staged.mkdir()
        archive.rename(staged / archive.name)
        (staged / "build.json").write_bytes(json_bytes(proof))
        require(not output.exists(), f"Existing build at {output}")
        staged.rename(output)
        print(output / archive.name)


if __name__ == "__main__":
    main()
