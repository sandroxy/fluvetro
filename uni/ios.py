"""Build a UIKit framework for a Uni plugin and Apple SDK."""
import argparse
import plistlib
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]


def build(mode, sdk, classic, version, simulator_arch):
    if (mode == "legacy") != (classic is not None):
        raise ValueError("Only the legacy component requires the classic iOS SDK")
    output = ROOT / "native/android/build/uni-ios" / mode
    if output.resolve() != output:
        raise ValueError("Unexpected link in the framework staging directory")
    sdk_root = subprocess.check_output(["xcrun", "--sdk", sdk, "--show-sdk-path"], text=True).strip()
    simulator = sdk == "iphonesimulator"
    # In the classic 5.26 SDK the arm64 slice targets the device. The
    # simulator slice is x86_64. Vapor ships a separate simulator framework.
    if simulator_arch and (not simulator or classic):
        raise ValueError("Only a UTS simulator build accepts a simulator architecture")
    arch = (simulator_arch or "x86_64") if simulator else "arm64"
    # The arm64 simulator ABI starts at iOS 14. Keep the binary and its plist aligned.
    minimum = "14.0" if simulator and arch == "arm64" else "13.0"
    triple = f"{arch}-apple-ios{minimum}" + ("-simulator" if simulator else "")
    target = ["-target", triple]
    output.mkdir(parents=True, exist_ok=True)
    bundle = output / "Fluvetro.framework"
    if bundle.exists():
        shutil.rmtree(bundle)
    headers = bundle / "Headers"
    headers.mkdir(parents=True)
    modules = bundle / "Modules/Fluvetro.swiftmodule"
    modules.mkdir(parents=True)
    module = modules / (f"{arch}-apple-ios" + ("-simulator" if simulator else "") + ".swiftmodule")
    swift = ["xcrun", "--sdk", sdk, "swiftc", *target, "-sdk", sdk_root, "-parse-as-library",
             "-module-name", "Fluvetro", "-O", "-emit-library", "-emit-module", "-emit-module-path", module,
             "-swift-version", "5", "-enable-library-evolution", "-emit-module-interface-path", module.with_suffix(".swiftinterface"),
             "-file-prefix-map", f"{ROOT}=.", "-emit-objc-header-path", headers / "Fluvetro-Swift.h",
             "-Xlinker", "-install_name",
             "-Xlinker", "@rpath/Fluvetro.framework/Fluvetro", "-o", bundle / "Fluvetro"]
    sources = sorted((ROOT / "native/ios/Sources/Fluvetro").glob("*.swift"))
    if not classic:
        sources.append(ROOT / "uni/ios/GlassBinding.swift")
    if classic:
        # Generate the same ObjC interface for the legacy component at compile time.
        subprocess.run(["xcrun", "--sdk", sdk, "swiftc", *target, "-sdk", sdk_root,
                        "-module-name", "Fluvetro", "-parse-as-library", "-emit-module", "-emit-module-path",
                        module, "-emit-objc-header-path",
                        headers / "Fluvetro-Swift.h", *sources], check=True)
        include = classic / "SDK/inc"
        includes = ["-I" + str(d) for d in [include, *sorted(include.iterdir())] if d.is_dir()]
        obj = output / "FluvetroComponent.o"
        subprocess.run(["xcrun", "--sdk", sdk, "clang", *target, "-isysroot", sdk_root, "-fobjc-arc",
                        *includes, "-F", output, "-c", ROOT / "uni/legacy/ios/FluvetroComponent.m",
                        "-o", obj], check=True)
        swift.extend([obj, "-F", classic / "SDK/Libs", "-framework", "DCUniBase"])
    subprocess.run([*swift, *sources], check=True)
    # Compiler diagnostics and source-location tables include local paths.
    for suffix in [".swiftsourceinfo", ".abi.json", ".private.swiftinterface"]:
        module.with_suffix(suffix).unlink(missing_ok=True)
    info = dict(CFBundleExecutable="Fluvetro", CFBundleName="Fluvetro", CFBundlePackageType="FMWK",
                CFBundleIdentifier="io.github.sandroxy.fluvetro", CFBundleVersion="1",
                CFBundleShortVersionString=version, MinimumOSVersion=minimum,
                CFBundleInfoDictionaryVersion="6.0", CFBundleSupportedPlatforms=["iPhoneSimulator" if simulator else "iPhoneOS"])
    (bundle / "Info.plist").write_bytes(plistlib.dumps(info))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--sdk", required=True, choices=("iphoneos", "iphonesimulator"))
    parser.add_argument("--mode", required=True, choices=("legacy", "uts"))
    parser.add_argument("--simulator-arch", choices=("x86_64", "arm64"))
    parser.add_argument("--classic", type=Path)
    parser.add_argument("--version", required=True)
    args = parser.parse_args()
    build(args.mode, args.sdk, args.classic, args.version, args.simulator_arch)
