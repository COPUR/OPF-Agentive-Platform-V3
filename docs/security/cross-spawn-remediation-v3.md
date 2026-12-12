# OPF-48: Remediate `cross-spawn` Dependabot Alerts in `OPF-Agentive-Platform-V3`

Updated transitive `cross-spawn` to `>= 7.1.2` across both presentation portals to resolve Dependabot alerts `#107`, `#109` (`Critical`, `GHSA-ghv9-86vm-4v8m`) and `#111`, `#112` (`High`, `GHSA-m6qr-m48x-3xhh`), superseding Dependabot PRs `#15` and `#25` with full change-evidence and CI verification (`scripts/test_portal_lockfile_sync.py` wired into `.github/workflows/change-evidence.yml`):

- `presentation-layer/developer-portal/package-lock.json` (`cross-spawn >= 7.1.2`)
- `presentation-layer/internal-hitl-dashboard/package-lock.json` (`cross-spawn >= 7.1.2`)
