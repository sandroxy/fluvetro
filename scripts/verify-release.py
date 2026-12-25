#!/usr/bin/env python3
"""Fetch and verify public assets before a manual GitHub Actions step can use them."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import tempfile

from release_assets import NPM_NAME, REPOSITORY, Release, require, sha256, sidecars


def download(url):
    # Give curl a seekable destination so a retried transfer cannot append to partial bytes.
    with tempfile.TemporaryDirectory() as temporary:
        target = Path(temporary) / "download"
        subprocess.run(["curl", "-q", "--fail", "--silent", "--show-error", "--location", "--http1.1",
                        "--proto", "=https", "--max-time", "90", "--retry", "3", "--retry-all-errors",
                        "--output", target, url], check=True)
        return target.read_bytes()


def github_files(release, channel, directory):
    repo = ["--repo", REPOSITORY]
    info = json.loads(subprocess.check_output([
        "gh", "release", "view", release.version, *repo,
        "--json", "tagName,isDraft,isPrerelease,isImmutable,assets"]))
    require(info["tagName"] == release.version and info["isDraft"] is False
            and info["isPrerelease"] is False, "Expected a published stable GitHub Release")
    existing = {asset["name"] for asset in info["assets"]}
    archives = set(release.archives)
    mirrors = set(release.aars.values())
    mirrors.update({name + ".sha256" for name in mirrors})
    wanted = archives | {name + ".sha256" for name in release.checksummed} | {release.manifest}
    if channel == "android":
        require(info["isImmutable"] is False, "Cannot add AARs to an immutable release")
        require(existing.isdisjoint(mirrors), f"Inspect existing mirrors: {sorted(existing & mirrors)}")
    else:
        wanted.update(mirrors)
    require(wanted <= existing, f"Missing release assets: {sorted(wanted - existing)}")
    if channel != "android":
        require(existing == wanted, f"Unexpected release assets: {sorted(existing - wanted)}")
    patterns = [arg for name in sorted(wanted) for arg in ("--pattern", name)]
    directory.mkdir()
    subprocess.run(["gh", "release", "download", release.version, *repo,
                    "--dir", directory, *patterns], check=True)
    return {name: (directory / name).read_bytes() for name in wanted}


def check_npm_version(version):
    # A 404, inaccessible registry or missing metadata must never authorize a first publish.
    package = json.loads(download("https://registry.npmjs.org/@sandrox%2ffluvetro"))
    versions = package["versions"]
    latest = package["dist-tags"]["latest"]
    require(package["name"] == NPM_NAME and isinstance(versions, dict) and latest in versions,
            "Expected an existing public npm package")
    require(version not in versions, f"{NPM_NAME}@{version} already exists")
    require(re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", latest)
            and tuple(map(int, latest.split("."))) < tuple(map(int, version.split("."))),
            f"Refusing to replace npm latest ({latest}) with {version}")


def verify(release, channel, directory, uts_hash=None, legacy_hash=None, prepared=None):
    if channel == "uniapp":
        require(all(re.fullmatch("[0-9a-f]{64}", value or "") for value in (uts_hash, legacy_hash)),
                "Supply the accepted UTS and legacy SHA-256 values")
    if prepared is None:
        files = github_files(release, channel, directory)
    else:
        require(channel == "android" and not directory.exists() and not prepared.is_symlink(),
                "Review requires a staged directory and a new local mirror directory")
        files = {}
        for file in prepared.iterdir():
            require(file.is_file() and not file.is_symlink(), f"Unexpected input {file.name}")
            files[file.name] = file.read_bytes()
    if channel == "uniapp":
        require(sha256(files[release.uts]) == uts_hash and sha256(files[release.legacy]) == legacy_hash,
                "Uni archives differ from the accepted digests")
    manifest = json.loads(files[release.manifest])
    archives = {name: files[name] for name in release.archives}
    central = {}
    for module, name in release.aars.items():
        url = f"https://repo.maven.apache.org/maven2/io/github/sandroxy/{module}/{release.version}/{name}"
        central[name] = download(url)
        require(sha256(central[name]) == manifest["sha256"][name], f"Central AAR differs for {name}")
    initial = release.public_files(archives, central, manifest["mavenPayloads"], manifest["iosBuild"])
    for name, content in initial.items():
        require(files[name] == content, f"Invalid release metadata or checksum for {name}")
    if prepared is not None:
        require(set(files) == set(initial), "Unexpected local attachment")
        directory.mkdir()
        for name, content in initial.items():
            with (directory / name).open("xb") as output:
                output.write(content)
    mirrors = central | sidecars(central)
    if channel == "android":
        # Only Central downloads may become mirrors. Never overwrite even a partial upload.
        for name, content in mirrors.items():
            with (directory / name).open("xb") as output:
                output.write(content)
    else:
        for name, content in mirrors.items():
            require(files[name] == content, f"GitHub mirror differs from Central for {name}")
    if channel == "npm":
        check_npm_version(release.version)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--channel", choices=("android", "npm", "uniapp"), required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--directory", type=Path, required=True)
    parser.add_argument("--prepared", type=Path, help="Rehearse Central mirrors against local GitHub inputs")
    parser.add_argument("--uts-sha256")
    parser.add_argument("--legacy-sha256")
    args = parser.parse_args()
    release = Release(args.version)
    verify(release, args.channel, args.directory, args.uts_sha256, args.legacy_sha256, args.prepared)
    print(f"Verified {args.channel} assets for Fluvetro {release.version} at {release.commit}")


if __name__ == "__main__":
    main()
