# OPF-Agentive-Platform-V3 Free Self-Hosted CI Runner (`copur-free`)

`COPUR/OPF-Agentive-Platform-V3` is a private repository and must execute CI jobs on free self-hosted `copur-free` runners (`ADR-021`) rather than GitHub-hosted `ubuntu-latest`.

- `.github/workflows/change-evidence.yml` uses `runs-on: ${{ fromJSON(vars.CI_RUNNER_LABELS || '["self-hosted", "linux", "copur-free"]') }}` and pins `actions/checkout` by commit SHA (`11d5960a326750d5838078e36cf38b85af677262`).
- Enforced by `scripts/test_workflow_runners.py` (`test_private_repo_workflows_use_copur_free_and_no_ubuntu_latest`).
