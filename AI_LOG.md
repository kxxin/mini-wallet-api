# AI Log

| Task | Agent produced | What I checked | Decision |
|---|---|---|---|
| Step 2: Data model | 2 entities (Account, Transfer), TransferStatus enum and 2 repositories | BigDecimal for balance and amount; unique idempotency key confirmed in H2 (duplicate insert rejected); `./mvnw test` passes | Accepted |
| Step 3a: Account endpoints | CreateAccountRequest/AccountResponse DTOs, AccountService, AccountController (POST /accounts, GET /accounts/{id}), GlobalExceptionHandler (404, 400 with {error, message}), MockMvc tests | Read diff; DTOs used, no entities returned; status codes 201/404/400; `./mvnw test` passes; tested with curl | Accepted |
| Step 3a follow-up: agent-flagged gaps | Agent flagged: (1) malformed JSON / non-numeric id returned Spring's default error body; (2) 1.234 accepted but stored as 1.23 | Asked it to add `@Digits(integer = 17, fraction = 2)` and JSON error handlers. First manual curl still returned 201 and echoed 1.234 because I was running the old build; after restarting, 1.234 → 400 with {error, message} | Changed: extended scope; verified after restart |