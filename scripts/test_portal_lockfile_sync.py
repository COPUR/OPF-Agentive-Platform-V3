import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PORTALS = (
    "presentation-layer/developer-portal",
    "presentation-layer/internal-hitl-dashboard",
)


class PortalLockfileSyncTest(unittest.TestCase):
    def _package_versions(self, target: str, pkg: str) -> list[str]:
        lock = json.loads((ROOT / target / "package-lock.json").read_text(encoding="utf-8"))
        direct = f"node_modules/{pkg}"
        suffix = f"/node_modules/{pkg}"
        return [
            meta.get("version")
            for name, meta in lock.get("packages", {}).items()
            if name == direct or name.endswith(suffix)
        ]

    def _assert_min_package_version(self, pkg: str, min_version: tuple[int, ...]) -> None:
        for target in PORTALS:
            versions = self._package_versions(target, pkg)
            self.assertTrue(versions, f"{target}: missing {pkg}")
            for version in versions:
                parsed = tuple(int(part) for part in version.split(".")[: len(min_version)])
                self.assertGreaterEqual(parsed, min_version, f"{target}: {pkg}@{version}")

    def test_cross_spawn_lock_entries_are_patched(self):
        self._assert_min_package_version("cross-spawn", (7, 1, 2))

    def test_critical_and_high_portal_deps_are_patched(self):
        for pkg, min_version in (
            ("next", (16, 4, 5)),
            ("sharp", (0, 35, 5)),
            ("postcss", (8, 5, 23)),
            ("browserslist", (4, 29, 6)),
            ("js-yaml", (4, 3, 3)),
            ("minimatch", (11, 0, 13)),
            ("nanoid", (3, 3, 20)),
            ("source-map-js", (1, 3, 0)),
            ("zod", (4, 6, 7)),
            ("baseline-browser-mapping", (2, 11, 44)),
        ):
            self._assert_min_package_version(pkg, min_version)

    def test_brace_expansion_lock_entries_are_patched(self):
        for target in PORTALS:
            versions = self._package_versions(target, "brace-expansion")
            self.assertTrue(versions, f"{target}: missing brace-expansion")
            for version in versions:
                parsed = tuple(int(part) for part in version.split(".")[:3])
                if parsed[0] == 1:
                    self.assertGreaterEqual(parsed, (1, 1, 21), f"{target}: brace-expansion@{version}")
                else:
                    self.assertGreaterEqual(parsed, (5, 0, 12), f"{target}: brace-expansion@{version}")


if __name__ == "__main__":
    unittest.main()
