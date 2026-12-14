import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
WORKFLOWS_DIR = ROOT / ".github" / "workflows"


class WorkflowRunnersTest(unittest.TestCase):
    def test_private_repo_workflows_use_copur_free_and_no_ubuntu_latest(self):
        yml_files = sorted(WORKFLOWS_DIR.glob("*.yml"))
        self.assertTrue(yml_files, "Expected workflow files in .github/workflows")
        for wf in yml_files:
            content = wf.read_text(encoding="utf-8")
            self.assertIn("copur-free", content, f"{wf.name} must target copur-free")
            self.assertIn("self-hosted", content, f"{wf.name} must target self-hosted")
            self.assertNotIn("ubuntu-latest", content, f"{wf.name} must not use paid ubuntu-latest")


if __name__ == "__main__":
    unittest.main()
