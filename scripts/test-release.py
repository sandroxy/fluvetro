#!/usr/bin/env python3
"""Exercise publication checks offline with a signed candidate and its acceptance receipt."""
import argparse
from importlib.util import module_from_spec, spec_from_file_location
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from release_assets import NPM_NAME, ROOT, Release, json_bytes, sha256, sidecars


def script(name):
    spec = spec_from_file_location(name, ROOT / "scripts" / f"{name}.py")
    module = module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


local = script("publish-accepted")
remote = script("verify-release")


class ReleaseChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.release, _, cls.frozen, central = local.accepted_files(args.candidate, args.acceptance)
        cls.initial = local.github_files(cls.release, cls.frozen, central, args.xcframework)
        cls.aars = {Path(name).name: data for name, data in central.items() if name.endswith(".aar")}
        cls.mirrors = cls.aars | sidecars(cls.aars)

    def setUp(self):
        self.files = self.initial.copy()
        self.info = dict(tagName=self.release.version, isDraft=False, isPrerelease=False, isImmutable=False)
        self.directory = Path(self.enterContext(tempfile.TemporaryDirectory())) / "downloads"

    def run_channel(self, channel, **kwargs):
        def view(command):
            self.assertEqual(command[:4], ["gh", "release", "view", self.release.version])
            return json_bytes(dict(self.info, assets=[{"name": name} for name in self.files]))

        def download_files(command, check):
            self.assertTrue(check)
            self.assertEqual(command[:4], ["gh", "release", "download", self.release.version])
            directory = command[command.index("--dir") + 1]
            for i, arg in enumerate(command):
                if arg == "--pattern":
                    name = command[i + 1]
                    (directory / name).write_bytes(self.files[name])

        def fetch(url):
            if url == "https://registry.npmjs.org/@sandrox%2ffluvetro":
                return json_bytes({"name": NPM_NAME, "versions": {"0.0.0": {}}, "dist-tags": {"latest": "0.0.0"}})
            name = url.split("/")[-1]
            module = name.removesuffix(f"-{self.release.version}.aar")
            self.assertEqual(url, f"https://repo.maven.apache.org/maven2/io/github/sandroxy/{module}/"
                                  f"{self.release.version}/{name}")
            return self.aars[name]

        with patch.object(subprocess, "check_output", view), patch.object(subprocess, "run", download_files), \
                patch.object(remote, "download", fetch):
            remote.verify(self.release, channel, self.directory, **kwargs)

    def test_handoff_is_isolated_and_never_replaces_files(self):
        local.stage(self.directory, self.initial)
        archives = set(self.release.archives)
        self.assertEqual(set(self.initial), archives | {name + ".sha256" for name in self.release.checksummed}
                         | {self.release.manifest})
        unexpected = self.directory / "unreviewed"
        unexpected.write_bytes(b"preserve")
        with self.assertRaises(ValueError):
            local.stage(self.directory, self.initial)
        self.assertEqual(unexpected.read_bytes(), b"preserve")

    def test_incomplete_or_changed_acceptance(self):
        for group in ("automatedConsumers", "manualDeviceMatrix"):
            with self.subTest(group=group), self.assertRaises(ValueError):
                receipt = json.loads(args.acceptance.read_bytes())
                check = next(iter(receipt["checks"][group].values()))
                if group == "automatedConsumers":
                    check["evidence"]["exitCode"] = 1
                else:
                    check["status"] = "pending"
                self.directory.write_bytes(json_bytes(receipt))
                local.accepted_files(args.candidate, self.directory)

    def test_mirrors_use_central_bytes(self):
        self.run_channel("android")
        for name, data in self.mirrors.items():
            self.assertEqual((self.directory / name).read_bytes(), data)

    def test_local_preview_matches_final_release_and_never_overwrites(self):
        staged = self.directory.parent / "staging"
        local.stage(staged, self.initial)
        with patch.object(remote, "download", side_effect=lambda url: self.aars[url.split("/")[-1]]):
            remote.verify(self.release, "android", self.directory, prepared=staged)
            self.assertEqual({f.name: f.read_bytes() for f in self.directory.iterdir()}, self.initial | self.mirrors)
            with self.assertRaisesRegex(ValueError, "new local"):
                remote.verify(self.release, "android", self.directory, prepared=staged)
            (staged / self.release.swift).write_bytes(self.frozen[self.release.swift])
            with self.assertRaisesRegex(ValueError, "Unexpected local attachment"):
                remote.verify(self.release, "android", staged.parent / "extra", prepared=staged)

    def test_no_surplus_archives_for_downstream_publication(self):
        self.files.update(self.mirrors)
        self.files[self.release.packed_npm] = self.frozen[self.release.packed_npm]
        with self.assertRaisesRegex(ValueError, "Unexpected release assets"):
            self.run_channel("npm")

    def test_reject_partial_mirror_or_unavailable_release(self):
        for key in ("isImmutable", "isDraft", "isPrerelease"):
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.info[key] = True
                self.run_channel("android")
            self.info[key] = False
        self.files.update([next(iter(self.mirrors.items()))])
        with self.assertRaisesRegex(ValueError, "existing mirrors"):
            self.run_channel("android")

    def test_central_mismatch_prevents_any_mirror(self):
        self.aars = self.aars | {next(iter(self.aars)): b"changed"}
        with self.assertRaisesRegex(ValueError, "Central"):
            self.run_channel("android")
        self.assertFalse(any(self.directory.glob("*.aar*")))

    def test_only_public_names_and_original_payloads(self):
        r = self.release
        self.assertEqual(len(self.initial), 8)
        self.assertEqual(len(self.initial | self.mirrors), 12)
        self.assertTrue({r.central, r.maven, r.swift, r.packed_npm}.isdisjoint(self.initial))
        self.assertEqual(self.frozen[r.packed_npm], self.initial[f"fluvetro-react-native-{r.version}.tgz"])
        for name in (r.uts, r.legacy):
            self.assertEqual(self.frozen[name], self.initial[name])

    def test_reject_unbound_binary(self):
        self.files[self.release.xcframework] += b"replacement"
        with self.assertRaisesRegex(ValueError, "XCFramework"):
            self.run_channel("android")

    def test_npm_update(self):
        self.files.update(self.mirrors)
        self.run_channel("npm")
        self.assertEqual((self.directory / self.release.npm).read_bytes(), self.initial[self.release.npm])

    def test_npm_refuses_duplicate_version_or_registry_failure(self):
        version = self.release.version
        existing = json_bytes({"name": NPM_NAME, "versions": {version: {}}, "dist-tags": {"latest": version}})
        with patch.object(remote, "download", return_value=existing), self.assertRaisesRegex(ValueError, "exists"):
            remote.check_npm_version(version)
        with patch.object(remote, "download", side_effect=subprocess.CalledProcessError(22, "curl")), \
                self.assertRaises(subprocess.CalledProcessError):
            remote.check_npm_version(version)

    def test_npm_refuses_stale_checksum(self):
        self.files.update(self.mirrors)
        self.files[self.release.npm + ".sha256"] = b"stale"
        with self.assertRaisesRegex(ValueError, "checksum"):
            self.run_channel("npm")

    def test_npm_refuses_wrong_source_commit(self):
        self.files.update(self.mirrors)
        manifest = json.loads(self.files[self.release.manifest])
        manifest["source"]["commit"] = "0" * 40
        self.files[self.release.manifest] = json_bytes(manifest)
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.run_channel("npm")

    def test_npm_requires_verified_mirrors(self):
        self.files.update(self.mirrors)
        self.files[next(iter(self.aars))] = b"changed"
        with self.assertRaisesRegex(ValueError, "mirror differs"):
            self.run_channel("npm")

    def test_shared_and_legacy_uni(self):
        self.files.update(self.mirrors)
        self.run_channel("uniapp", uts_hash=sha256(self.files[self.release.uts]),
                         legacy_hash=sha256(self.files[self.release.legacy]))

    def test_uni_refuses_swapped_digests(self):
        self.files.update(self.mirrors)
        with self.assertRaisesRegex(ValueError, "accepted digests"):
            self.run_channel("uniapp", uts_hash=sha256(self.files[self.release.legacy]),
                             legacy_hash=sha256(self.files[self.release.uts]))

    def test_release_tag_must_be_canonical(self):
        for invalid in ("v1.0.0", "../main", "1.0.0-rc", "1.0.0\n"):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                Release(invalid)
        with patch("release_assets.git", return_value=b"commit\n"), self.assertRaisesRegex(ValueError, "annotated"):
            Release(self.release.version)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--candidate", required=True, type=Path)
    parser.add_argument("--acceptance", required=True, type=Path)
    parser.add_argument("--xcframework", required=True, type=Path)
    args = parser.parse_args()
    unittest.main(argv=[__file__], verbosity=2)
