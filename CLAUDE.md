\# Mini Wallet API

Goal: a small REST API for wallet accounts and money transfers.

Stack: Java 21, Spring Boot, Spring Data JPA, H2, JUnit 5, MockMvc.

Rules:

\- Money uses BigDecimal, never double.

\- Every transfer runs in one database transaction.

\- POST /transfers requires an Idempotency-Key header; a repeated key returns the first result.

\- Every new feature comes with tests. Run `./mvnw test` before saying a task is done.

\- Small changes only; explain each change in one paragraph.

