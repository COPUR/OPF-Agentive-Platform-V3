# OPF Agentive SDLC And Scrum Mapping (V3)

This resource maps business intake, scrum execution, and architecture governance to actual classes under `com.xbank.opf.patterns` in `OPF-Agentive-Platform-V3`.

## Business Intake And Backlog Mapping

| Business Activity | OPF V3 Component | Notes |
|---|---|---|
| 10-Role Agent-FTE Catalogue | `com.xbank.opf.patterns.fte.AgentFteCatalog` | Governs Agents 1–10 (`AgentFteRole`), prompts, seeded identities, and RBAC collaborators. |
| Agent-FTE Coordination | `com.xbank.opf.patterns.fte.FteHarnessCoordinator` | Resolves identities, enforces token budgets, and routes tasks. |
| SDLC Architecture Workflow | `com.xbank.opf.patterns.fte.workflow.SdlcArchitectureWorkflowImpl` | Coordinates Temporal activities in `SdlcArchitectureActivitiesImpl`. |
| Scrum Ceremonies Automation | `com.xbank.opf.patterns.fte.scrum.workflow.ScrumCeremoniesWorkflowImpl` | Automates standups, refinements, and architecture ceremonies. |
| PII & Prompt Sanitization | `com.xbank.opf.patterns.harness.AiDataSanitizer` | Sanitizes prompts, memory history, model responses, and Kafka payloads. |
| Agent Economics & Budget | `com.xbank.opf.patterns.fte.economics.FteCostOptimizer` | Enforces token budgets and raises `InsufficientFteBudgetException`. |
| Autonomous Kafka Ingestion | `com.xbank.opf.patterns.fte.integration.adapter.in.AgentIngestionKafkaListener` | Sanitizes and routes Open Finance events to `AUTONOMOUS_INGESTION`. |

## Scrum And Governance Cycle

| Ceremony / ADM Phase | V3 Agent-FTE Ownership | Output |
|---|---|---|
| Sprint Planning (ADM A–D) | Agents 1, 2, 6, 8, 10 (`AgentFteCatalog`) | Scoped OPF microservice architecture, data ownership, and backlog tasks. |
| Daily Standup (ADM G) | Agents 3, 5, 7 (`AiDataSanitizer`, `FteCostOptimizer`) | Sanitization gates, budget tracking, and change-evidence CI status. |
| Sprint Review (ADM E–F) | Agents 4, 9 (`FteScrumController`, `WebClientJiraAdapter`) | HITL review tracking, SRE sizing, and OpenAPI contract verification. |
| Retrospective (ADM H) | Agent 5 (`SkillEvolutionWorkflowImpl`) | DORA/rework review and sanitized memory updates (`MongoMemoryBank`). |
