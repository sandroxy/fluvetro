#!/usr/bin/env python3
"""Check a signed release and prepare local handoff files. Never upload or publish."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile

from release_assets import ROOT, ORIGIN, Release, SWIFT_ROOTS, json_bytes, require, select, sha256, unzip


def read_file(path):
    require(path.is_file() and not path.is_symlink(), f"Expected a regular file at {path}")
    return path.read_bytes()


def verify_receipt(receipt, release, identity, source):
    policy = release.policy
    targets = policy["acceptance"]
    verifier = receipt["verifier"]
    revision = verifier["commit"]
    require(re.fullmatch("[0-9a-f]{40}", revision) and verifier["dirty"] is False
            and verifier["repository"] == policy["verifierRepository"], "Invalid acceptance verifier")
    require(receipt["schemaVersion"] == policy["acceptanceReceiptSchemaVersion"]
            and receipt["kind"] == "plugin-candidate-acceptance" and receipt["status"] == "accepted"
            and receipt["candidateSource"] == source and receipt["acceptanceRequirements"] == targets
            and all(receipt[key] == value for key, value in identity.items()), "Receipt differs from candidate")
    recorded = datetime.fromisoformat(receipt["recordedAt"])
    require(recorded <= datetime.now(timezone.utc), "Acceptance timestamp is in the future")
    checks = receipt["checks"]
    require(checks["manualDeviceMatrix"] == {t: {"status": "passed"} for t in targets["manualTargets"]},
            "Incomplete device acceptance")
    automatic = checks["automatedConsumers"]
    require(set(automatic) == set(targets["automatedTargets"]), "Incomplete automated acceptance")
    for target, check in automatic.items():
        evidence = check["evidence"].copy()
        recorded_hash = evidence.pop("runSha256")
        require(sha256(json_bytes(evidence)) == recorded_hash, f"Altered run evidence for {target}")
        expected = dict(identity, schemaVersion=1, kind="plugin-candidate-automated-run",
                        target=target, status="passed", exitCode=0,
                        command=["verification/fluvetro/verify.sh", "--candidate", identity["candidateId"], target],
                        verifier=dict(repository=verifier["repository"], commit=revision,
                                      headAfter=revision, dirtyBefore=False, dirtyAfter=False))
        start = datetime.fromisoformat(evidence["startedAt"])
        end = datetime.fromisoformat(evidence["completedAt"])
        require(check["status"] == "passed" and start <= end <= recorded
                and all(evidence[key] == value for key, value in expected.items()),
                f"Invalid acceptance run for {target}")


def verify_signatures(release, central, repository, fingerprint):
    require(re.fullmatch("[A-F0-9]{40}", fingerprint), "Set FLUVETRO_SIGNING_FINGERPRINT independently")
    paths = release.maven_paths
    require(central.keys() == repository.keys() | {p + ".asc" for p in paths}
            and all(central[k] == v for k, v in repository.items()), "Maven repository and Central bundle differ")
    with tempfile.TemporaryDirectory() as directory:
        payload = Path(directory) / "artifact"
        signature = Path(directory) / "artifact.asc"
        for name in sorted(paths):
            payload.write_bytes(repository[name])
            signature.write_bytes(central[name + ".asc"])
            result = subprocess.run(["gpg", "--batch", "--no-auto-key-retrieve", "--status-fd=1",
                                     "--verify", signature, payload], capture_output=True, text=True)
            valid = [line.split() for line in result.stdout.splitlines() if line.startswith("[GNUPG:] VALIDSIG ")]
            require(result.returncode == 0 and len(valid) == 1 and fingerprint in (valid[0][2], valid[0][-1]),
                    f"Untrusted or invalid signature on {name}: {result.stderr.strip()}")


def accepted_files(candidate_path, receipt_path):
    raw = read_file(candidate_path)
    candidate = json.loads(raw)
    release = Release(candidate["version"])
    policy = release.policy
    source = dict(repository=ORIGIN, commit=release.commit, dirty=False)
    roles = release.frozen | {"native-android-maven-central-bundle": release.central}
    require(candidate["kind"] == "plugin-release-candidate" and candidate["plugin"] == "fluvetro"
            and candidate["schemaVersion"] == policy["candidateSchemaVersion"]
            and candidate["source"] == source and candidate["state"] == "candidate"
            and candidate["acceptanceEligible"] is True and candidate["acceptance"] == policy["acceptance"]
            and candidate["qualifications"] == dict.fromkeys(policy["qualifications"], True)
            and set(policy["artifactRoles"]["required"]) == set(release.frozen)
            and policy["artifactRoles"]["conditional"] == {"androidMavenSigned": ["native-android-maven-central-bundle"]},
            "Expected an eligible signed Fluvetro candidate at the annotated tag")

    # Derive every filename from the release contract, never from an untrusted manifest path.
    files = {name: read_file(candidate_path.parent / name) for name in roles.values()}
    records = [dict(role=role, file=name, bytes=len(files[name]), sha256=sha256(files[name]))
               for role, name in sorted(roles.items())]
    digest = sha256("".join("{role}\t{file}\t{bytes}\t{sha256}\n".format(**item) for item in records).encode())
    identifier = f"fluvetro-{release.version}-{release.commit[:12]}-{digest[:12]}"
    require(candidate["artifacts"] == records and candidate["artifactSetSha256"] == digest
            and candidate["candidateId"] == identifier, "Frozen candidate files or identity changed")
    identity = dict(plugin="fluvetro", version=release.version, candidateId=identifier,
                    artifactSetSha256=digest, candidateManifestSha256=sha256(raw))
    verify_receipt(json.loads(read_file(receipt_path)), release, identity, source)
    central = unzip(files.pop(release.central))
    verify_signatures(release, central, unzip(files[release.maven]),
                      os.environ.get("FLUVETRO_SIGNING_FINGERPRINT", "").upper())
    require(unzip(files[release.swift]) == select(release.source, *SWIFT_ROOTS),
            "Frozen Swift archive differs from the tag")
    release.verify_npm(files[release.packed_npm])
    libraries = {name: central[f"io/github/sandroxy/{module}/{release.version}/{name}"]
                 for module, name in release.aars.items()}
    release.verify_uni(files[release.uts], libraries, legacy=False)
    release.verify_uni(files[release.legacy], libraries, legacy=True)
    return release, identifier, files, central


def github_files(release, frozen, central, framework):
    require(framework.name == release.xcframework, "Unexpected XCFramework filename")
    proof = json.loads(read_file(framework.parent / "build.json"))
    require(proof["builderSha256"] == sha256(read_file(ROOT / "scripts/build-xcframework.py")),
            "Use the builder revision recorded for this XCFramework")
    archives = {release.xcframework: read_file(framework), release.npm: frozen[release.packed_npm],
                release.uts: frozen[release.uts], release.legacy: frozen[release.legacy]}
    libraries = {name: central[f"io/github/sandroxy/{module}/{release.version}/{name}"]
                 for module, name in release.aars.items()}
    maven = {path: sha256(central[path]) for path in release.maven_paths}
    return release.public_files(archives, libraries, maven, proof)


def stage(directory, files):
    """Expose only a complete public set. Reuse identical outputs without replacing anything."""
    require(not directory.is_symlink(), f"Unexpected link at {directory}")
    if directory.exists():
        existing = {file.name: read_file(file) for file in directory.iterdir()}
        require(existing == files, f"Inspect unexpected or changed release files in {directory}")
        return
    directory.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=directory.parent) as temporary:
        for name, data in files.items():
            (Path(temporary) / name).write_bytes(data)
        Path(temporary).rename(directory)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--candidate", required=True, type=Path)
    parser.add_argument("--acceptance", required=True, type=Path)
    parser.add_argument("--xcframework", type=Path, help="Exact native ZIP from build-xcframework.py (GitHub only)")
    parser.add_argument("--channel", required=True, choices=("github", "maven", "npm", "uniapp"))
    args = parser.parse_args()
    if (args.channel == "github") != (args.xcframework is not None):
        parser.error("Supply --xcframework for the github channel only")
    release, identifier, files, central = accepted_files(args.candidate, args.acceptance)
    frozen = args.candidate.absolute().parent
    version = release.version
    print(f"Verified {identifier}. Local instructions only. Nothing published.")
    if args.channel == "github":
        public = github_files(release, files, central, args.xcframework)
        digest = sha256(public[release.manifest])
        directory = ROOT / ".build/publication" / f"{identifier}-{digest[:12]}"
        print(f"Public manifest SHA-256: {digest}")
        stage(directory, public)
        print(f"GitHub Release: Fluvetro {version}, existing annotated tag {version} at {release.commit}")
        print(f"Attach only the following files from {directory}")
        print(*sorted(public), sep="\n")
        print("After Central publication run Mirror Android AAR with version=" + version)
    elif args.channel == "maven":
        bundle = frozen / release.central
        print(f"Central: {len(central)} files, {sum(map(len, central.values()))} bytes uncompressed,"
              f" {bundle.stat().st_size} bytes ZIP. Check Usage Center before a new deployment.")
        print(f"User-managed deployment fluvetro-{version}: {bundle}")
    elif args.channel == "npm":
        print("Check the public release and mirrors. Stop if this npm version already exists.")
        print("Choose exactly one path. For a new package only, use interactive login and 2FA:")
        print(shlex.join(["npm", "publish", str(frozen / release.packed_npm), "--access", "public",
                          "--ignore-scripts", "--registry", "https://registry.npmjs.org/"]))
        print("For an update to an existing package, use Publish npm with the new version instead.")
        print(f"Expected npm SHA-256: {sha256(files[release.packed_npm])}")
    else:
        print(f"HBuilderX: publish only uni_modules/Sandrox-Fluvetro from {frozen / release.uts}")
        print(f"Legacy offline archive: {frozen / release.legacy}")
        print(f"Verify UniApp Release Assets: version={version}")
        print(f"uts_sha256={sha256(files[release.uts])}\nlegacy_sha256={sha256(files[release.legacy])}")


if __name__ == "__main__":
    main()
