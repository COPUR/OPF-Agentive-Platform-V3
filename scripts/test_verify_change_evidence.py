import unittest
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))

from verify_change_evidence import build_report


class VerifyChangeEvidenceTest(unittest.TestCase):
    def test_accepts_docs_only_change(self):
        report = build_report(["docs/gap_todo_v3.md"])

        self.assertTrue(report.is_valid)
        self.assertFalse(report.needs_evidence)

    def test_rejects_source_change_without_test_or_docs(self):
        report = build_report([
            "identity-access/party-data-service/src/main/java/com/xbank/opf/party/application/service/TppProvisioningService.java"
        ])

        self.assertFalse(report.is_valid)
        self.assertFalse(report.has_test_evidence)
        self.assertFalse(report.has_documentation_evidence)

    def test_rejects_source_change_without_docs(self):
        report = build_report([
            "identity-access/party-data-service/src/main/java/com/xbank/opf/party/application/service/TppProvisioningService.java",
            "identity-access/party-data-service/src/test/java/com/xbank/opf/party/application/service/TppProvisioningServiceTest.java",
        ])

        self.assertFalse(report.is_valid)
        self.assertTrue(report.has_test_evidence)
        self.assertFalse(report.has_documentation_evidence)

    def test_accepts_source_change_with_test_and_docs(self):
        report = build_report([
            "identity-access/party-data-service/src/main/java/com/xbank/opf/party/application/service/TppProvisioningService.java",
            "identity-access/party-data-service/src/test/java/com/xbank/opf/party/application/service/TppProvisioningServiceTest.java",
            "docs/gap_todo_v3.md",
        ])

        self.assertTrue(report.is_valid)
        self.assertTrue(report.has_test_evidence)
        self.assertTrue(report.has_documentation_evidence)

    def test_ignores_generated_and_dependency_paths(self):
        report = build_report([
            "frontend-x-bank-souq/node_modules/pkg/index.js",
            "cognitive-layer/target/generated/Foo.java",
        ])

        self.assertTrue(report.is_valid)
        self.assertEqual((), report.changed_paths)

    def test_rejects_docker_compose_change_without_test_evidence(self):
        report = build_report([
            "identity-access/docker-compose.yml",
            "infrastructure/sandbox/docker-compose.yml",
            "docs/runbooks/mongodb-major-upgrade-fcv.md",
        ])

        self.assertFalse(report.is_valid)
        self.assertEqual(2, len(report.source_paths))
        self.assertFalse(report.has_test_evidence)
        self.assertTrue(report.has_documentation_evidence)

    def test_accepts_docker_compose_change_with_test_and_runbook(self):
        report = build_report([
            "identity-access/docker-compose.yml",
            "infrastructure/sandbox/docker-compose.yml",
            "docs/runbooks/mongodb-major-upgrade-fcv.md",
            "scripts/test_compose_mongodb_lts.py",
        ])

        self.assertTrue(report.is_valid)
        self.assertEqual(2, len(report.source_paths))
        self.assertTrue(report.has_test_evidence)
        self.assertTrue(report.has_documentation_evidence)


if __name__ == "__main__":
    unittest.main()
