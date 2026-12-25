#!/usr/bin/env python3
"""Build and freeze local artifacts. No upload or tag creation."""
import argparse
import hashlib
import json
from pathlib import Path
import plistlib
import re
import subprocess
import sys
import tarfile
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "native/android"
BUILD = ANDROID / "build"
POLICY = json.loads((ROOT / "release-policy.json").read_bytes())
VERSION = json.loads((ROOT / "react-native/package.json").read_bytes())["version"]
MODULES = ("fluvetro", "fluvetro-controls")
GROUP = "io.github.sandroxy"
MAVEN_CHECKSUMS = ("md5", "sha1", "sha256")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def output(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def digest(data):
    return hashlib.sha256(data).hexdigest()


def commit():
    require(not output("git", "status", "--porcelain", "--untracked-files=all"), "Commit the intended source before freezing")
    return output("git", "rev-parse", "HEAD")


def write_zip(path, entries):
    with zipfile.ZipFile(path, "x", compression=zipfile.ZIP_DEFLATED) as bundle:
        for name, data in sorted(entries.items()):
            info = zipfile.ZipInfo(name)
            mode = 0o755 if name.endswith("/Fluvetro.framework/Fluvetro") else 0o644
            info.external_attr = (0o100000 | mode) << 16
            bundle.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED)


def sign(path, key):
    signature = path.with_name(path.name + ".asc")
    subprocess.run(["gpg", "--armor", "--detach-sign", "--local-user", key,
                    "--output", signature, path], check=True)
    status = output("gpg", "--batch", "--no-auto-key-retrieve", "--status-fd=1", "--verify", signature, path)
    require(any(line.startswith("[GNUPG:] VALIDSIG ") and key in line.split()[2:]
                for line in status.splitlines()), "Unexpected signing identity")
    return signature.read_bytes()


def maven(work, key):
    payload = {}
    aars = {}
    for module in MODULES:
        directory = GROUP.replace(".", "/") + "/" + module + "/" + VERSION
        for suffix in (".aar", ".pom", ".module", "-sources.jar", "-javadoc.jar"):
            name = f"{directory}/{module}-{VERSION}{suffix}"
            data = (BUILD / "repository" / name).read_bytes()
            payload[name] = data
            if suffix == ".aar":
                aars[module] = data
        stem = f"{directory}/{module}-{VERSION}"
        metadata = json.loads(payload[stem + ".module"])
        component = metadata["component"]
        require((component["group"], component["module"], component["version"]) ==
                (GROUP, module, VERSION), f"Unexpected component in {stem}.module")
        # Verify what Gradle will resolve against the actual bytes being archived.
        # A detached classifier alone does not expose a documentation variant.
        expected_docs = {kind: f"{module}-{VERSION}-{kind}.jar" for kind in ("sources", "javadoc")}
        for variant in metadata["variants"]:
            attributes = variant["attributes"]
            kind = attributes.get("org.gradle.docstype")
            items = variant.get("files", [])
            if kind or attributes.get("org.gradle.category") == "documentation":
                require(attributes.get("org.gradle.category") == "documentation"
                        and attributes.get("org.gradle.usage") == "java-runtime"
                        and kind in expected_docs and len(items) == 1 and items[0]["url"] == expected_docs[kind],
                        f"Invalid documentation variant for {module}")
                del expected_docs[kind]
            for item in items:
                path = directory + "/" + item["url"]
                require(path in payload and digest(payload[path]) == item["sha256"]
                        and len(payload[path]) == item["size"], f"Stale metadata for {path}")
        require(not expected_docs, f"Missing documentation variants for {module}: {sorted(expected_docs)}")
    files = dict(payload)
    for name, data in payload.items():
        for algorithm in MAVEN_CHECKSUMS:
            files[name + "." + algorithm] = hashlib.new(algorithm, data).hexdigest().encode()
    repo = work / f"fluvetro-maven-{VERSION}.zip"
    write_zip(repo, files)
    artifacts = {"native-android-maven-repository": repo}
    if key:
        with tempfile.TemporaryDirectory(dir=work) as temporary:
            for name, data in payload.items():
                file = Path(temporary) / Path(name).name
                file.write_bytes(data)
                files[name + ".asc"] = sign(file, key)
        central = work / f"fluvetro-central-{VERSION}.zip"
        write_zip(central, files)
        print(f"Central bundle: {len(MODULES)} modules, {len(files)} files, "
              f"{sum(map(len, files.values()))} bytes uncompressed, {central.stat().st_size} bytes ZIP.",
              file=sys.stderr)
        artifacts["native-android-maven-central-bundle"] = central
    return artifacts, aars


def npm_package(work):
    package = BUILD / "react-native"
    result = json.loads(output("npm", "pack", "--ignore-scripts", "--offline", "--json",
                               "--pack-destination", work, package))
    archive = work / result[0]["filename"]
    with tarfile.open(archive, "r:gz") as bundle:
        files = {item.name: bundle.extractfile(item).read() for item in bundle if item.isfile()}
    manifest = json.loads(files["package/package.json"])
    require(manifest["name"] == "@sandrox/fluvetro" and manifest["version"] == VERSION
            and not manifest.get("private") and manifest["publishConfig"]["access"] == "public",
            "Unexpected npm identity or access")
    for directory, prefix in [(ROOT / "native/ios/Sources/Fluvetro", "ios/Core/"),
                              (ROOT / "react-native/src", "src/"),
                              (ROOT / "react-native/android/src/main", "android/src/main/")]:
        for source in directory.rglob("*"):
            if source.is_file() and source.name != ".DS_Store":
                name = "package/" + prefix + source.relative_to(directory).as_posix()
                require(files.get(name) == source.read_bytes(), f"Missing or stale npm input {name}")
    for name in ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md", "README.md",
                 "FluvetroReactNative.podspec", "ios/FluvetroControl.mm", "android/build.gradle"):
        require("package/" + name in files, f"Missing {name}")
    return archive


def uni_package(work, mode, aars):
    legacy = mode == "legacy"
    package = "Sandrox-Fluvetro"
    root = BUILD / "uni" / mode / package
    entries = {}
    for path in root.rglob("*"):
        require(not path.is_symlink(), "Unexpected package link")
        if path.is_file():
            name = path.relative_to(root).as_posix()
            require(not any(c.startswith(".") for c in path.relative_to(root).parts), f"Hidden path {name}")
            entries[name] = path.read_bytes()
            require(b"/Users/" not in entries[name], f"Machine path in {name}")
    manifest = json.loads(entries["package.json"])
    require((manifest["id"], manifest["version"]) == (package, VERSION), "Unexpected UNI identity")
    prefix = "android/" if legacy else "utssdk/app-android/libs/"
    for module, aar in aars.items():
        require(entries[prefix + module + "-release.aar"] == aar, "UNI and Maven artifacts differ")
    if legacy:
        require(prefix + "fluvetro-legacy-release.aar" in entries, "Missing nvue component")
    for name in ("readme.md", "changelog.md", "LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md"):
        require(name in entries, f"Missing {name}")
    framework = ("ios/" if legacy else "utssdk/app-ios/Frameworks/") + "Fluvetro.framework/"
    info = plistlib.loads(entries[framework + "Info.plist"])
    require(info["CFBundleSupportedPlatforms"] == ["iPhoneOS"] and info["CFBundleShortVersionString"] == VERSION,
            f"Unexpected iOS platform or version in {mode}")
    require(entries.get(framework + "Modules/Fluvetro.swiftmodule/arm64-apple-ios.swiftinterface"),
            f"Missing arm64 Swift interface in {mode}")
    # Simulator frameworks can also contain arm64. Check the binary's platform
    # and deployment target independently of the package metadata.
    binary = root / framework / "Fluvetro"
    build = output("xcrun", "vtool", "-show-build", binary)
    require(output("xcrun", "lipo", "-archs", binary) == "arm64" and
            re.findall(r"(?m)^\s*platform\s+(\S+)", build) == ["IOS"] and
            re.findall(r"(?m)^\s*minos\s+(\S+)", build) == [info["MinimumOSVersion"]] and
            output("xcrun", "otool", "-D", binary).splitlines()[1:] == ["@rpath/Fluvetro.framework/Fluvetro"],
            f"Invalid iOS dynamic library in {mode}")
    channel = "uniapp-legacy" if legacy else "uniapp"
    archive = work / f"fluvetro-{channel}-{VERSION}.zip"
    write_zip(archive, {package + "/" + k: v for k, v in entries.items()} if legacy else entries)
    return archive


def freeze(work, artifacts, revision, signed):
    flags = {"androidMavenSigned": signed, "artifactProvenanceVerified": True, "canonicalTagUnused": signed}
    roles = POLICY["artifactRoles"]
    expected = roles["required"] + sum((v for k, v in roles["conditional"].items() if flags[k]), [])
    require(sorted(flags) == POLICY["qualifications"] and sorted(artifacts) == sorted(expected), "Inconsistent release policy")
    records = [{"role": role, "file": path.name, "bytes": path.stat().st_size,
                "sha256": digest(path.read_bytes())} for role, path in sorted(artifacts.items())]
    identity = digest("".join("{role}\t{file}\t{bytes}\t{sha256}\n".format(**item) for item in records).encode())
    identifier = f"fluvetro-{VERSION}-{revision[:12]}-{identity[:12]}"
    manifest = dict(schemaVersion=POLICY["candidateSchemaVersion"], kind="plugin-release-candidate",
                    plugin="fluvetro", version=VERSION, state="candidate" if signed else "rehearsal",
                    acceptanceEligible=signed, candidateId=identifier, artifactSetSha256=identity,
                    source=dict(repository=POLICY["sourceRepository"], commit=revision, dirty=False),
                    qualifications=flags, acceptance=POLICY["acceptance"], artifacts=records)
    (work / "candidate.json").write_text(json.dumps(manifest, indent=2) + "\n")
    destination = work.parent / identifier
    require(not destination.exists(), f"Already frozen at {destination}")
    work.rename(destination)
    print(destination / "candidate.json")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classic-sdk", required=True, type=Path)
    parser.add_argument("--classic-ios-sdk", required=True, type=Path)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--rehearsal", action="store_true")
    group.add_argument("--signing-fingerprint", type=str.upper)
    args = parser.parse_args()
    key = args.signing_fingerprint
    require(re.fullmatch(r"\d+\.\d+\.\d+", VERSION), "Expected a release version")
    require(args.rehearsal or re.fullmatch(r"[0-9A-F]{40}", key), "Use the full signing fingerprint")
    revision = commit()
    require(not output("git", "tag", "--list", VERSION), "Tag already exists locally")
    if key:
        require(output("git", "remote", "get-url", "origin") == POLICY["sourceRepository"], "Check origin")
        require(not output("git", "ls-remote", "--tags", "origin", "refs/tags/" + VERSION), "Remote tag already exists")
    subprocess.run([ANDROID / "gradlew", "-p", ANDROID, "--max-workers=3",
                    "prepareReactNative", "prepareUniLegacy", "prepareUniUts",
                    "-PiosSdk=iphoneos", f"-PclassicSdk={args.classic_sdk.resolve(strict=True)}",
                    f"-PclassicIosSdk={args.classic_ios_sdk.resolve(strict=True)}"], cwd=ROOT, check=True)
    destination = ROOT / ".build/releases"
    destination.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination) as output_dir:
        work = Path(output_dir)
        artifacts, aars = maven(work, key)
        swift = work / f"fluvetro-swift-{VERSION}.zip"
        subprocess.run(["git", "archive", "--format=zip", "--output", swift, revision, "--", "Package.swift",
                        "native/ios", "LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md", "licenses"], cwd=ROOT, check=True)
        artifacts["native-ios-swift-package"] = swift
        artifacts["react-native-package"] = npm_package(work)
        for mode in ("legacy", "uts"):
            artifacts[f"uniapp-{mode}-package"] = uni_package(work, mode, aars)
        require(revision == commit(), "Source changed during preparation")
        freeze(work, artifacts, revision, bool(key))


if __name__ == "__main__":
    main()
