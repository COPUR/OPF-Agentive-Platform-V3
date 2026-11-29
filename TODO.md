# TODO Checklist — OPF-Agentive-Platform-V3

**Backlog:** [BACKLOG.md](BACKLOG.md) | **Gap List:** [docs/gap_todo_v3.md](docs/gap_todo_v3.md) | **ADM Review:** [docs/togaf_adm_cycle_review_v3.md](docs/togaf_adm_cycle_review_v3.md)

## P0 — Security Boundary, AI Data Protection & Consent Persistence
- [x] Implement Spring Security OAuth2 resource-server configuration (`ApiSecurityConfig`, `JwtClaimAuthorizationManager`).
- [x] Add first-pass regex sanitizer (`AiDataSanitizer`), Kafka/WebSocket payload scrubbing, and 10-role `AgentFteCatalog`.
- [x] Replace mock SCA status and Keycloak credentials with `ConsentManagementService` and `IdpClientProvisioningPort`.
- [x] Add root aggregator `pom.xml`, align 6 modules on Java 26 JVM (`21` bytecode target) + ByteBuddy `1.17.5` + JaCoCo `0.8.15`, and add `.gitignore` artifact guardrails.
- [x] Add server-side DPoP proof validation (`DpopProofValidator`, `OPF3-US-011`).
- [ ] Add mTLS enforcement across Kong & mesh boundaries (`OPF3-US-017`).
- [x] Replace untyped `PartyDataMongoRepository` and add typed MongoDB documents, indexes, and conditional adapters for Consent, TPP & Party (`OPF3-US-006`).
- [x] Replace regex-only sanitization with structured JSON field classification + irreversible token reconstruction map + regression corpus (`OPF3-US-007`, `OPF3-US-008`).
- [ ] Add Keycloak Admin API integration test and OpenAPI validation in CI (`OPF3-US-012`).

## P1 — Kong API Platform, Mediator/ACL Resilience & Observability
- [ ] Split Kong routes by API family and add TPP quotas, spike arrest, replay protection, and correlation audit logs (`OPF3-US-016`).
- [x] Implement `mediator-layer` transactional outbox, Kafka retry/DLQ/idempotency, and typed BaaS/Finacle ACL adapters (`OPF3-US-013`, `OPF3-US-014`).
- [ ] Register Temporal workers, add PDB/HPA/NetworkPolicies, and document DR/BCP runbooks (`OPF3-US-018`).
- [ ] Add OpenTelemetry tracing, SLO/SLI baselines, runtime log redaction tests, and CAB/ARB evidence packs (`OPF3-US-019`).
- [ ] Replace mock Vault tokens and wire `opf-nebras-java-sdk` / `opf-nebras-mcp-server` / portal UIs to live routes (`OPF3-US-004`, `OPF3-US-015`).

## P2 — Governance, Diagrams & Toolchain Modernization
- [x] Fix `ai-patterns/src/main/resources/scrum-business.md` legacy paths and create TOGAF ADM review + diagram (`OPF3-US-005`, `OPF3-US-020`).
- [ ] Create ADR registry, ArchUnit boundary tests, threat models, CI build/IaC/scan workflows, and release checklist (`OPF3-US-003`, `OPF3-US-021`).
- [ ] Upgrade Spring Boot `3.2.x` -> `4.1.x` for native `--release 26` classfiles (`OPF3-US-022`).
