# OPF-Agentive-Platform-V3 Visibility-Based Free CI Runner Policy

Per `owner` approval (`OPF-112`), `COPUR/OPF-Agentive-Platform-V3` selects its free CI runner strictly from repository visibility without requiring repository variables or self-hosted runner re-registration:

- **Public repository (`github.event.repository.private == false`)**: runs on standard GitHub-hosted `ubuntu-latest` (unwrapped scalar string, never inside a `self-hosted` label list, even if `CI_RUNNER_LABELS` is set).
- **Private repository (`github.event.repository.private == true`)**: automatically restores the free self-hosted runner label list `["self-hosted", "linux", "copur-free"]`.
- **Paid and nonstandard runners**: forbidden in all visibility modes (`macos-*`, `windows-*`, larger/ARM paid runners, or wrapped `["self-hosted", "ubuntu-latest"]`).

## Workflow Configuration

- `.github/workflows/change-evidence.yml` (`verify-change-evidence`, 1 job) uses:
  ```yaml
  runs-on: ${{ github.event.repository.private && fromJSON('["self-hosted","linux","copur-free"]') || 'ubuntu-latest' }}
  ```
- Preserves all workflow triggers (`pull_request`, `push` on `master`), `contents: read` permissions, SHA-pinned `actions/checkout` (`11d5960a326750d5838078e36cf38b85af677262`), and every existing verification gate.

## Verification

- Executable Gherkin specification: `tests/features/ci_runner_by_repository_visibility.feature`
- Cucumber step definitions and runner: `tests/steps/ci_runner_visibility_steps.py` and `tests/test_ci_runner_visibility_cucumber.py`
- Workflow runner policy unit suite: `scripts/test_workflow_runners.py` (positive and negative cases covering public, private, `CI_RUNNER_LABELS` override immunity, paid/nonstandard rejection, and gate preservation)
