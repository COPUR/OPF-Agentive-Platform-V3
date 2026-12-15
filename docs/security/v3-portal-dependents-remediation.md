# OPF-24: V3 Portal Lockfile Security Remediation (`next`, `sharp`, `postcss`, `zod`, `minimatch`, `brace-expansion`, `browserslist`, `js-yaml`, `nanoid`, `source-map-js`, `baseline-browser-mapping`)

- **Scope (`COPUR/OPF-Agentive-Platform-V3`):** `presentation-layer/developer-portal` and `presentation-layer/internal-hitl-dashboard`.
- **Remediated Versions (both portals):**
  - `next`: `16.4.5` (clears critical & high RCE / DoS / SSRF / cache alerts)
  - `sharp`: `0.35.5` (clears high alerts)
  - `postcss`: `8.5.23` (clears high & medium alerts)
  - `brace-expansion`: `5.1.4` (clears high & medium alerts)
  - `browserslist`: `4.29.6` (clears high alerts)
  - `js-yaml`: `4.3.3` (clears high alerts)
  - `minimatch`: `11.0.8` (clears medium alerts)
  - `nanoid`: `3.3.20` (clears high alerts)
  - `source-map-js`: `1.3.0` (clears high alerts)
  - `zod`: `4.6.7` (clears high alerts)
  - `baseline-browser-mapping`: `2.11.44` (clears medium alerts)
  - `cross-spawn`: `7.1.2` (preserved from `#28`)
- **Verification:** `scripts/test_portal_lockfile_sync.py` verifies all patched dependency versions across both V3 portal lockfiles alongside `npm ci --ignore-scripts && npm run build` (both portals), `verify_change_evidence.py`, and `gitleaks` (pre-existing `npm run lint` errors in `src/app/page.tsx` are untouched/out of scope).
