# TOGAF 10 ADM Cycle Review — OPF-Agentive-Platform-V3

**Repository:** `COPUR/OPF-Agentive-Platform-V3`  
**Review Date:** 2026-11-18  
**Methodology:** TOGAF 10 Architecture Development Method (ADM) + BDAT Traceability  
**Diagram Reference:** ![TOGAF ADM Cycle](diagrams/rendered/TOGAF_ADM_Cycle_v3.svg)

---

## 1. Executive Summary

`OPF-Agentive-Platform-V3` hardens the V2 prototype into a regulated Open Finance architecture baseline:
- **Regulated Identity & Security Gates:** `identity-access/party-data-service` implements `ApiSecurityConfig`, `OpenFinanceJwtAuthenticationConverter`, `JwtClaimAuthorizationManager`, `ConsentManagementService`, `TppProvisioningService`, and `KeycloakClientProvisioningAdapter` with 20 Spring Security & domain unit/slice tests.
- **10-Role Agent-FTE Workforce & First-Pass Sanitization:** `ai-patterns` expands `AgentFteRole` to 10 specialized roles (`AgentFteCatalog`), adds `AiDataSanitizer` + `LocalAiModelClient`, and keeps `cognitive-layer` decoupled behind `FetchAccountsUseCase` -> `OpenFinanceWorkflowPort`.
- **Delivery & Toolchain Reconciliation:** Adds a root aggregator `pom.xml`, unifies all 6 Java modules on **Java 26 JVM runtime** (Java 21 bytecode target under Spring Boot `3.2.x`, ByteBuddy `1.17.5`, JaCoCo `0.8.15`), adds `.gitignore` build-artifact guardrails, fixes stale `scrum-business.md` class references, and tracks open work in [`BACKLOG.md`](../BACKLOG.md), [`TODO.md`](../TODO.md), and [`docs/gap_todo_v3.md`](gap_todo_v3.md).

---

## 2. Phase-by-Phase TOGAF ADM Assessment

| ADM Phase | BDAT Domain | Current V3 Baseline (Implemented) | Remaining Gaps (`gap_todo_v3.md`) | Backlog Epic |
| :--- | :--- | :--- | :--- | :--- |
| **Preliminary Phase** | Governance / Tech | Root `pom.xml` (added), `.gitignore` guardrails, [`delivery_standard_v3.md`](delivery_standard_v3.md), `.github/workflows/change-evidence.yml`, `scripts/verify_change_evidence.py`. | No formal `docs/architecture_decisions/` registry or ArchUnit fitness tests yet. | `OPF3-EPIC-01` |
| **Phase A: Architecture Vision** | Strategy | [`README.md`](../README.md), [`business_context_and_regulations_v3.md`](business_context_and_regulations_v3.md), [`refactor_gap_report.md`](refactor_gap_report.md), `C4_Context_v3.svg`. | Standardize remaining `UAECB`/`CBUAE` terms; unify React/Vite vs Next.js portal ownership. | `OPF3-EPIC-02` |
| **Phase B: Business Architecture** | Business | 10-role `AgentFteCatalog` ([`agent_fte_workforce_v3.md`](agent_fte_workforce_v3.md)), `ConsentManagementService` lifecycle, `TppProvisioningService` risk & reviewer state machine. | Align portal onboarding states & error envelopes with OpenAPI contract. | `OPF3-EPIC-03` |
| **Phase C: Data Architecture** | Data | `AiDataSanitizer`, `Agent3Scoper`, `MongoMemoryBank`, `InMemoryConsentRepository`, `InMemoryTppApplicationRepository`. | Replace `InMemory*` and untyped `PartyDataMongoRepository<Object>` with typed Mongo documents/indexes; add structured PII tokenization map and `pgvector` semantic-cache adapter. | `OPF3-EPIC-04` |
| **Phase C: Application Architecture** | Application | `FetchAccountsUseCase`, `ApiSecurityConfig`, `JwtClaimAuthorizationManager`, `KeycloakClientProvisioningAdapter`, OpenAPI `v0.1.0` YAML. | DPoP proof validation, PISP `/domestic-payments`, mediator outbox persistence, real `FinacleAdapter`/BaaS ACL, real HTTP/DPoP in SDK & MCP server. | `OPF3-EPIC-05` |
| **Phase D: Technology Architecture** | Technology | JDK 26 JVM runtime / Java 21 bytecode (`ByteBuddy 1.17.5`, `JaCoCo 0.8.15`), `infrastructure/sandbox/`, `infrastructure/openshift/`, `infrastructure/terraform/`. | mTLS/OPA enforcement at Kong, Temporal worker registration, OpenTelemetry tracing, ROSA-vs-EKS Terraform alignment, Spring Boot `4.1.x` upgrade (`OPF3-US-022`). | `OPF3-EPIC-06` |
| **Phase E & F: Migration & Backlog** | Migration | [`docs/refactor_gap_report.md`](refactor_gap_report.md), [`docs/gap_todo_v3.md`](gap_todo_v3.md), [`BACKLOG.md`](../BACKLOG.md), [`TODO.md`](../TODO.md). | Promote hardened slices to V4 (Agent Economics, Sandwich, SemanticCacheGate, typed BaaS ACL). | `OPF3-EPIC-07` |
| **Phase G & H: Governance & Change** | Governance | `verify_change_evidence.py`, PlantUML/SVG catalogue ([`docs/diagrams/README.md`](diagrams/README.md)). | Add CI OpenAPI validation, threat models, log redaction enforcement, and release checklist. | `OPF3-EPIC-08` |

---

## 3. Cross-References

- Product Backlog: [`BACKLOG.md`](../BACKLOG.md)
- Prioritized Engineering Checklist: [`TODO.md`](../TODO.md)
- Gap To-Do List: [`docs/gap_todo_v3.md`](gap_todo_v3.md)
- Refactor Gap Report: [`docs/refactor_gap_report.md`](refactor_gap_report.md)
