# Mini Wallet API

Goal: a small REST API for wallet accounts and money transfers.

## Environment
- Java 21, Spring Boot 4.2, Maven (use the wrapper), WSL Ubuntu
- Base package: com.kxxin.mini_wallet_api
- Database: H2 in-memory (Spring Data JPA)

## Commands
- Run tests: `./mvnw test`
- Run app: `./mvnw spring-boot:run` (port 8080)

## Project structure
- `entity/`     JPA entities (Account, Transfer)
- `repository/` Spring Data JPA repositories
- `service/`    business logic and transactions
- `controller/` REST controllers
- `dto/`        request/response records (never expose entities directly)
- `exception/`  custom exceptions + one @RestControllerAdvice handler

## Rules
- Money uses BigDecimal, never double or float.
- Every transfer runs in one database transaction (@Transactional in the service).
- POST /transfers requires an Idempotency-Key header; a repeated key returns the first result and moves no money.
- Validate input with Jakarta Validation (@NotBlank, @Positive, etc.).
- Return proper status codes: 201 created, 400 bad input, 404 not found.
- Use constructor injection, not @Autowired fields.
- Every new feature comes with tests. Run `./mvnw test` before saying a task is done.

## Working style
- Small changes only; explain each change in one paragraph.
- Stay in the scope of the current step. Ask before adding dependencies or new features.
- Do not commit or push; I review and commit myself.
- Do not edit CLAUDE.md or AI_LOG.md unless I ask.

## Current step
Step 2: data model (entities + repositories only).