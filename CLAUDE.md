# Project
A Spring Boot microservice that analyses the safety of DDL changes against an existing PostgreSQL database. It evaluates DDL statements across multiple criteria: lock contention, table rewrites, destructive operations, and constraint validation overhead. The tool spins up an ephemeral Docker PostgreSQL container, applies the DDL in a rolled-back transaction, and returns a structured safety report — suitable for CI/CD pipeline integration.

## Tech Stack
- Java 25
- Spring Boot 3.5.3
- Maven
- Flyway (flyway-core + flyway-database-postgresql)
- PostgreSQL 16 (via Testcontainers, image: `postgres:16-alpine`)
- HikariCP (connection pooling)
- Docker (required at runtime for the database container)

## Architecture

### API
- `POST /api/analysis` — accepts a DDL SQL string and optional table statistics, returns a safety analysis report
- DTOs: `AnalysisRequest`, `AnalysisResponse`, `SafetyIssueDto`, `TableStatDto`

### Services
- `AnalysisService` — orchestrates the analysis workflow (synchronized to prevent concurrent runs)
- `DatabaseContainerService` — manages the Testcontainers PostgreSQL lifecycle and HikariCP pools
- `MigrationService` — applies Flyway migrations and resets the schema between analyses
- `StatisticsInjectionService` — injects simulated row counts into `pg_class` for size-aware analysis
- `ContainerInitializer` — `@PostConstruct` startup hook

### Safety Checks (pluggable via `SafetyCheck` interface)
- `LockSafetyCheck` — detects ACCESS EXCLUSIVE / SHARE locks; severity scales with table size
- `TableRewriteCheck` — detects table rewrites by comparing `relfilenode` before and after DDL
- `DestructiveOperationCheck` — flags DROP TABLE, DROP COLUMN, TRUNCATE
- `ConstraintValidationCheck` — flags CHECK constraints and NOT NULL columns added without `NOT VALID` / DEFAULT

### Severity & Issue Types
- Severity: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`
- Issue types: `LOCK`, `TABLE_REWRITE`, `CONSTRAINT_VALIDATION`, `DESTRUCTIVE`

## Analysis Workflow (per request)
1. Inject simulated table statistics into `pg_class`
2. Capture pre-DDL state (e.g. `relfilenode`) for rewrite detection
3. Execute the user's DDL inside a transaction
4. Run all `SafetyCheck` implementations
5. Roll back the transaction (no persistent changes)
6. Reset the schema via Flyway for the next request
7. Return results — `safe: true` only if no HIGH or CRITICAL issues found

## Key Design Decisions
- DataSourceAutoConfiguration and FlywayAutoConfiguration are excluded; both are managed manually
- Two HikariCP pools per container: `app-pool` (appuser, 5 connections) and `superuser-pool` (postgres, 2 connections)
- Schema reset between requests: drops and recreates the public schema, then re-runs Flyway migrations
- Safety is determined as: no issues with severity HIGH or CRITICAL

## Package Structure
```
com.flywaysafetychecker/
├── FlywayCheckerApplication.java
├── ContainerInitializer.java
├── api/
│   ├── AnalysisController.java
│   └── dto/
├── service/
└── analysis/
    ├── SafetyCheck.java (interface)
    ├── SafetyIssue.java
    ├── Severity.java
    ├── IssueType.java
    └── checks/
```

## Testing
- Unit tests: `LockSafetyCheckTest` (JUnit 5 + AssertJ)
- Integration tests: `AnalysisControllerIntegrationTest` (`@SpringBootTest` + MockMvc against a real Docker container)

## Running the Application
Requires Docker running locally. The PostgreSQL container starts automatically on application startup.

```
mvn spring-boot:run
```
