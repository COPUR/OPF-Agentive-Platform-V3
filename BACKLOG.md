# Product Backlog — OPF-Agentive-Platform-V3 (TOGAF 10 ADM Aligned)

**ADM Review:** [docs/togaf_adm_cycle_review_v3.md](docs/togaf_adm_cycle_review_v3.md) | **Action Checklist:** [TODO.md](TODO.md) | **Gap List:** [docs/gap_todo_v3.md](docs/gap_todo_v3.md)

---

## Epics Overview

| Epic ID | TOGAF ADM Phase | Priority | Status | Title |
| :--- | :--- | :--- | :--- | :--- |
| `OPF3-EPIC-01` | Preliminary Phase | P0 / P2 | `IN_PROGRESS` | Maven Aggregator, Java 26 JVM Alignment, Guardrails & ADR/ArchUnit Registry |
| `OPF3-EPIC-02` | Phase A: Architecture Vision | P1 | `IN_PROGRESS` | API Contract Parity, Portal Ownership & Canonical CBUAE Terminology |
| `OPF3-EPIC-03` | Phase B: Business Architecture | P0 | `IN_PROGRESS` | 10-Role Agent-FTE Operating Model, Consent & TPP Admission Workflows |
| `OPF3-EPIC-04` | Phase C: Data Architecture | P0 / P1 | `IN_PROGRESS` | Typed MongoDB Persistence, Structured PII Tokenization & `pgvector` Cache |
| `OPF3-EPIC-05` | Phase C: Application Architecture | P0 / P1 | `IN_PROGRESS` | DPoP / FAPI2 Gates, Mediator Outbox, Real ACL & Live SDK/MCP Clients |
| `OPF3-EPIC-06` | Phase D: Technology Architecture | P1 / P2 | `READY` | Kong Routes/Quotas, mTLS Mesh, Temporal Workers, OTel & Spring Boot `4.1.x` |
| `OPF3-EPIC-07` | Phase E & F: Migration Planning | P1 | `IN_PROGRESS` | Phased Hardening Waves (Baseline -> Security -> Data -> Infra) |
| `OPF3-EPIC-08` | Phase G & H: Governance & Change | P2 | `IN_PROGRESS` | Change-Evidence CI, Threat Models, Release Checklist & Diagram Sync |

---

## User Stories by TOGAF ADM Phase

### Preliminary & Phase A (`OPF3-EPIC-01`, `OPF3-EPIC-02`)
- **`OPF3-US-001`** *(P0 | `DONE`)*: Add root aggregator `pom.xml`, align all 6 modules on Java 26 JVM runtime (`21` bytecode target), ByteBuddy `1.17.5`, and JaCoCo `0.8.15`.
- **`OPF3-US-002`** *(P0 | `DONE`)*: Apply `.gitignore` compile/runtime artifact guardrails across root and `opf-nebras-mcp-server/`.
- **`OPF3-US-003`** *(P2 | `READY`)*: Add ADR registry and ArchUnit module-boundary tests (`gap_todo_v3.md` P2).
- **`OPF3-US-004`** *(P1 | `READY`)*: Consolidate duplicate React/Vite (`frontend-x-bank-souq`) vs Next.js (`presentation-layer/*`) portal routes and env-driven WebSocket URLs.

### Phase B & Phase C — Business & Data (`OPF3-EPIC-03`, `OPF3-EPIC-04`)
- **`OPF3-US-005`** *(P0 | `DONE`)*: Expand Agent-FTE workforce to 10 roles via `AgentFteCatalog`, update onboarding/identities, and fix `ai-patterns/src/main/resources/scrum-business.md`.
- **`OPF3-US-006`** *(P0 | `DONE`)*: Replace untyped `PartyDataMongoRepository<Object>` with typed `PartyProfileDocument`, `ConsentDocument`, and `TppApplicationDocument` + indexes and conditional MongoDB adapters (`opf.persistence.mode=mongodb`, preserving default in-memory adapters).
- **`OPF3-US-007`** *(P0 | `DONE`)*: Add `StructuredOpenFinanceSanitizer` and `PiiTokenVault` for structured JSON field classification, HMAC-SHA256 irreversible token mapping, and deterministic out-of-prompt reconstruction.
- **`OPF3-US-008`** *(P0 | `DONE`)*: Add `AiSecurityRegressionCorpusTest` covering prompt injection, context poisoning, cross-scope vault isolation, and raw PII leakage.
- **`OPF3-US-009`** *(P1 | `READY`)*: Add `pgvector` semantic-cache port/adapter with real embeddings, trust scoring, and TTL freshness.

### Phase C — Application (`OPF3-EPIC-05`)
- **`OPF3-US-010`** *(P0 | `DONE`)*: Implement Spring Security resource-server gates (`ApiSecurityConfig`, `JwtClaimAuthorizationManager`), Consent lifecycle, and `IdpClientProvisioningPort` (local + Keycloak).
- **`OPF3-US-011`** *(P0 | `DONE`)*: Implement server-side RFC 9449 `DpopProofValidator` (`typ=dpop+jwt`, non-`none` asymmetric `alg`, public `jwk`, `htm`, `htu`, `iat` freshness, `jti` replay cache, `ath` SHA-256 hash, `cnf.jkt` binding) integrated into `JwtClaimAuthorizationManager`.
- **`OPF3-US-012`** *(P0 | `READY`)*: Add Keycloak Admin API integration test and secret binding for `opf.idp.provider=keycloak`.
- **`OPF3-US-013`** *(P1 | `DONE`)*: Implement `mediator-layer` hexagonal transactional outbox (`PaymentCommand`, `OutboxEvent`, `PersistPaymentCommandUseCase`, `PaymentCommandService`, `KafkaOutboxPublisherAdapter`) with idempotency deduplication, exponential-backoff retries, and DLQ routing.
- **`OPF3-US-014`** *(P1 | `DONE`)*: Replace `FinacleAdapter` placeholder return with typed `CoreBankingRequest` / `CoreBankingResponse` / `FinacleXmlMapper` behind `CoreBankingPort` and unit tests covering XML mapping and business vs technical error categories.
- **`OPF3-US-015`** *(P1 | `READY`)*: Replace mock `WebClientGithubAdapter`/`WebClientJiraAdapter` tokens with `VaultCredentialProviderPort` and wire SDK/MCP clients to live HTTP/DPoP transport.

### Phase D, E, F, G, H (`OPF3-EPIC-06`, `OPF3-EPIC-07`, `OPF3-EPIC-08`)
- **`OPF3-US-016`** *(P1 | `READY`)*: Split Kong routes (Open Finance, developer portal, partner portal, AI ingress) with TPP quotas, replay protection, and audit logs.
- **`OPF3-US-017`** *(P0 | `READY`)*: Enforce mTLS at Kong and service-mesh boundaries and model CAAP/FAPI2 controls as CI tests.
- **`OPF3-US-018`** *(P1 | `READY`)*: Register Temporal workers, retry policies, PDB/HPA/NetworkPolicies, and DR/BCP runbooks; align EKS-vs-ROSA Terraform naming.
- **`OPF3-US-019`** *(P1 | `READY`)*: Add OpenTelemetry distributed tracing, SLO/SLI docs, runtime log sanitization, and CAB/ARB evidence pack generation.
- **`OPF3-US-020`** *(P2 | `DONE`)*: Publish TOGAF ADM Cycle review, PlantUML `togaf_adm_cycle_v3.puml`, and updated diagram catalogue.
- **`OPF3-US-021`** *(P2 | `READY`)*: Add threat models, full Maven/npm/IaC CI workflows, OpenAPI CI validation, and CAB/CEC release checklist.
- **`OPF3-US-022`** *(P2 | `READY`)*: Upgrade Spring Boot `3.2.x` -> `4.1.x` for native `--release 26` classfile emission and packaging.
