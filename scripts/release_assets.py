"""Public Fluvetro artifacts, checked against the tagged source without executing it."""
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import plistlib
import re
import stat
import struct
import subprocess
import tarfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
REPOSITORY = "sandroxy/fluvetro"
ORIGIN = f"https://github.com/{REPOSITORY}.git"
NPM_NAME = "@sandrox/fluvetro"
MODULES = ("fluvetro", "fluvetro-controls")
NOTICES = ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md")
SWIFT_ROOTS = ("Package.swift", "native/ios", "licenses", *NOTICES)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def json_bytes(value):
    return (json.dumps(value, indent=2, ensure_ascii=False) + "\n").encode()


def sidecars(files):
    return {name + ".sha256": f"{sha256(data)}  {name}\n".encode() for name, data in files.items()}


def insert(files, name, data):
    path = PurePosixPath(name)
    require(name and str(path) == name and not path.is_absolute() and ".." not in path.parts
            and "\\" not in name and name not in files, f"Unsafe or duplicate entry {name}")
    files[name] = data


def unzip(data):
    files = {}
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for item in archive.infolist():
            require(not stat.S_ISLNK(item.external_attr >> 16), f"Unexpected link {item.filename}")
            if not item.is_dir():
                insert(files, item.filename, archive.read(item))
    return files


def read_tar(data, *, npm=False):
    files = {}
    with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz" if npm else "r:") as archive:
        for item in archive:
            if not npm and item.isdir():
                continue
            require(item.isfile() and (not npm or item.name.startswith("package/")),
                    f"Unexpected tar entry {item.name}")
            name = item.name.removeprefix("package/") if npm else item.name
            insert(files, name, archive.extractfile(item).read())
    return files


def select(files, *roots):
    return {name: data for name, data in files.items()
            if any(name == root or name.startswith(root + "/") for root in roots)}


def subtree(files, prefix):
    return {name[len(prefix):]: data for name, data in files.items() if name.startswith(prefix)}


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


class Release:
    def __init__(self, version):
        require(re.fullmatch(r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}", version),
                "Expected a stable version such as 1.0.0")
        self.version = version
        ref = f"refs/tags/{version}"
        require(git("cat-file", "-t", ref).strip() == b"tag", "Expected an annotated release tag")
        self.commit = git("rev-parse", ref + "^{commit}").decode().strip()
        require(git("cat-file", "tag", ref).splitlines()[:3] ==
                [f"object {self.commit}".encode(), b"type commit", f"tag {version}".encode()],
                "Tag must directly name the release commit and version")
        # Read Git objects only. The publication tools on the default branch may
        # have changed since this version was accepted.
        self.source = read_tar(git("archive", "--format=tar", self.commit))
        self.input_digest = sha256("".join(f"{name}\t{sha256(data)}\n"
                                           for name, data in sorted(self.source.items())).encode())
        self.policy = json.loads(self.source["release-policy.json"])
        require(self.policy["plugin"] == "fluvetro" and self.policy["sourceRepository"] == ORIGIN,
                "Unexpected release policy")
        require(re.findall(rb"(?m)^fluvetroVersion=(.+)$", self.source["native/android/gradle.properties"])
                == [version.encode()], "Tagged Android version differs")
        self.maven = f"fluvetro-maven-{version}.zip"
        self.central = f"fluvetro-central-{version}.zip"
        self.swift = f"fluvetro-swift-{version}.zip"
        self.packed_npm = f"sandrox-fluvetro-{version}.tgz"
        self.npm = f"fluvetro-react-native-{version}.tgz"
        self.xcframework = f"fluvetro-{version}.xcframework.zip"
        self.uts = f"fluvetro-uniapp-{version}.zip"
        self.legacy = f"fluvetro-uniapp-legacy-{version}.zip"
        self.manifest = f"fluvetro-native-{version}.json"
        self.frozen = {
            "native-android-maven-repository": self.maven,
            "native-ios-swift-package": self.swift,
            "react-native-package": self.packed_npm,
            "uniapp-legacy-package": self.legacy,
            "uniapp-uts-package": self.uts,
        }
        self.aars = {module: f"{module}-{version}.aar" for module in MODULES}

        self.archives = (self.npm, self.uts, self.legacy, self.xcframework)
        self.checksummed = (self.npm, self.uts, self.legacy)
        self.maven_paths = {f"io/github/sandroxy/{module}/{version}/{module}-{version}{suffix}"
                            for module in MODULES
                            for suffix in (".aar", ".pom", ".module", "-sources.jar", "-javadoc.jar")}

    def verify_npm(self, data):
        files = read_tar(data, npm=True)
        adapter = subtree(self.source, "react-native/")
        metadata = json.loads(adapter["package.json"])
        require(metadata.pop("private") is True and metadata["name"] == NPM_NAME
                and metadata["version"] == self.version and metadata["repository"]["url"] == ORIGIN
                and metadata["publishConfig"] == {"access": "public"}
                and json.loads(files.pop("package.json")) == metadata, "Unexpected npm metadata")
        expected = select(adapter, *metadata["files"])
        expected.update(select(self.source, *NOTICES))
        core = subtree(self.source, "native/ios/Sources/Fluvetro/")
        expected.update({"ios/Core/" + name: data for name, data in core.items()})
        require(core and files == expected, "npm inventory or payload differs from the tagged sources")

    def verify_uni(self, data, libraries, *, legacy):
        files = unzip(data)
        if legacy:
            prefix = "Sandrox-Fluvetro/"
            require(all(name.startswith(prefix) for name in files), "Unexpected legacy root")
            files = subtree(files, prefix)
        meta = json.loads(files["package.json"])
        require(meta["id"] == "Sandrox-Fluvetro" and meta["version"] == self.version,
                "Unexpected Uni ID or version")
        mode = "legacy" if legacy else "uts"
        inputs = select(self.source, *NOTICES)
        inputs["readme.md"] = self.source[f"uni/{mode}/readme.md"]
        inputs["changelog.md"] = self.source["uni/changelog.md"]
        if legacy:
            require(meta["_dp_type"] == "nativeplugin" and files["android/fluvetro-legacy-release.aar"],
                    "Missing legacy component")
        else:
            clients = meta["uni_modules"]["platforms"]["client"]
            require(meta["dcloudext"]["type"] == "uts" and set(clients) == {"uni-app", "uni-app-x"}
                    and clients["uni-app"]["app"]["nvue"]["extVersion"] == self.version
                    and all(client["app"][os]["extVersion"] == self.version
                            for client in clients.values() for os in ("android", "ios")),
                    "Incomplete shared UTS module")
            inputs.update(select(subtree(self.source, "uni/uts/"), "components", "utssdk"))
        android = "android/" if legacy else "utssdk/app-android/libs/"
        for module, name in self.aars.items():
            inputs[android + module + "-release.aar"] = libraries[name]
        for name, content in inputs.items():
            require(files[name] == content, f"Unexpected {mode} payload at {name}")
        # Each mode embeds its own iOS bridge. The complete ZIP digest pins its binary.
        ios = "ios/" if legacy else "utssdk/app-ios/Frameworks/"
        framework = subtree(files, ios + "Fluvetro.framework/")
        info = plistlib.loads(framework["Info.plist"])
        require(info["CFBundleSupportedPlatforms"] == ["iPhoneOS"]
                and info["CFBundleShortVersionString"] == self.version and framework["Fluvetro"]
                and framework["Modules/Fluvetro.swiftmodule/arm64-apple-ios.swiftinterface"],
                f"Invalid {mode} iOS framework")

    def verify_xcframework(self, data):
        files = unzip(data)
        for name in NOTICES:
            require(files[name] == self.source[name], f"Stale XCFramework notice: {name}")
        entries = subtree(files, "Fluvetro.xcframework/")
        expected = {"Info.plist"}
        slices = plistlib.loads(entries["Info.plist"])["AvailableLibraries"]
        variants = {"ios-arm64": ["arm64"], "ios-arm64_x86_64-simulator": ["arm64", "x86_64"]}
        require(len(slices) == len(variants), "Missing or extra XCFramework slice")
        for item in slices:
            name = item["LibraryIdentifier"]
            architectures = variants.pop(name)
            simulator = name.endswith("-simulator")
            require(item["SupportedPlatform"] == "ios" and item["LibraryPath"] == "Fluvetro.framework"
                    and item.get("SupportedPlatformVariant") == ("simulator" if simulator else None)
                    and sorted(item["SupportedArchitectures"]) == architectures, f"Unexpected slice: {name}")
            prefix = name + "/Fluvetro.framework/"
            info = plistlib.loads(entries[prefix + "Info.plist"])
            require(info["CFBundleShortVersionString"] == self.version and info["MinimumOSVersion"] == "13.0"
                    and info["CFBundleSupportedPlatforms"] == ["iPhoneSimulator" if simulator else "iPhoneOS"],
                    f"Unexpected platform metadata: {name}")
            expected.update(prefix + f for f in ("Info.plist", "Fluvetro", "Headers/Fluvetro-Swift.h",
                                                 "Modules/module.modulemap"))
            binary = entries[prefix + "Fluvetro"]
            # lipo writes a universal header even for a single architecture.
            require(struct.unpack_from(">II", binary) == (0xcafebabe, len(architectures)),
                    f"Unexpected binary header: {name}")
            cpus = {"arm64": 0x0100000c, "x86_64": 0x01000007}
            remaining = {cpus[arch] for arch in architectures}
            for index in range(len(architectures)):
                cpu, _, offset, size, _ = struct.unpack_from(">5I", binary, 8 + index * 20)
                require(cpu in remaining and 8 < size <= len(binary) - offset
                        and binary[offset:offset + 8] == b"!<arch>\n",
                        f"Missing static library in {name}")
                remaining.remove(cpu)
            for arch in architectures:
                triple = arch + "-apple-ios" + ("-simulator" if simulator else "")
                stem = prefix + "Modules/Fluvetro.swiftmodule/" + triple
                expected.update((stem + ".swiftinterface", stem + ".swiftdoc"))
                interface = entries[stem + ".swiftinterface"]
                require(all(symbol in interface for symbol in (b"GlassControl", b"GlassSurface", b"GlassOptions",
                                                               b"-enable-library-evolution"))
                        and b"GlassBinding" not in interface and b"DCUni" not in interface,
                        f"Unexpected Swift interface: {triple}")
        require(set(entries) == expected and all(entries.values()) and len(files) == len(expected) + len(NOTICES),
                "Unexpected XCFramework inventory")

    def public_files(self, archives, libraries, maven, build):
        """Keep candidate-only inputs private. Bind every download to this tag and public index."""
        require(set(archives) == set(self.archives) and set(libraries) == set(self.aars.values()),
                "Incorrect public archive inventory")
        require(set(maven) == self.maven_paths and all(re.fullmatch("[0-9a-f]{64}", h) for h in maven.values()),
                "Incomplete Maven inventory")
        for module, name in self.aars.items():
            path = f"io/github/sandroxy/{module}/{self.version}/{name}"
            require(sha256(libraries[name]) == maven[path], f"Unexpected Maven bytes for {name}")
        require(set(build) == {"commit", "version", "sha256", "builderSha256", "xcode", "sdk"}
                and build["commit"] == self.commit and build["version"] == self.version
                and build["sha256"] == sha256(archives[self.xcframework])
                and re.fullmatch("[0-9a-f]{64}", build["builderSha256"]) and build["xcode"] and build["sdk"],
                "XCFramework build does not match the release")
        self.verify_xcframework(archives[self.xcframework])
        self.verify_npm(archives[self.npm])
        self.verify_uni(archives[self.uts], libraries, legacy=False)
        self.verify_uni(archives[self.legacy], libraries, legacy=True)
        hashes = {name: sha256(data) for name, data in sorted((archives | libraries).items())}
        source = dict(repository=ORIGIN, commit=self.commit, dirty=False, inputSha256=self.input_digest)
        manifest = json_bytes(dict(schemaVersion=2, kind="fluvetro-native-release", version=self.version,
                                   source=source, sha256=hashes, mavenPayloads=dict(sorted(maven.items())),
                                   iosBuild=build))
        return archives | sidecars({name: archives[name] for name in self.checksummed}) | {self.manifest: manifest}
