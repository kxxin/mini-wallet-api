# Mini Wallet API

A small REST API for wallet accounts and money transfers, built with Spring Boot.

You can create accounts with a starting balance, move money between them, and see each
account's transfer history. Transfers are safe to retry: each one carries an
`Idempotency-Key`, so sending the same request twice never moves money twice.

## Features

- **Accounts**: create an account and look up its balance.
- **Transfers**: move money from one account to another in a single database transaction.
  Both balances change together, or neither changes.
- **Idempotency**: `POST /transfers` requires an `Idempotency-Key` header. Repeating a key
  returns the first result and moves no money. Reusing a key for a *different* transfer
  returns `409 Conflict`.
- **Concurrency safety**: accounts are locked during a transfer (always in the same order, so
  two opposite transfers cannot deadlock), and two simultaneous requests with the same key
  still produce only one transfer.
- **Exact money**: amounts use `BigDecimal` with at most 2 decimal places, never `double`.
- **Clear errors**: bad input returns `400`, unknown accounts return `404`, and every error
  has the same JSON shape.

## Tech stack

- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Validation)
- H2 in-memory database
- Maven (wrapper included)

## Getting started

### Requirements

- Java 21 (JDK). Maven is not needed; the project includes the Maven wrapper.

### Run the app

```bash
./mvnw spring-boot:run
```

The API starts on `http://localhost:8080`.

The database is in memory, so **all data is lost when the app stops**.

### Run the tests

```bash
./mvnw test
```

### Look at the database (optional)

The H2 console is enabled at `http://localhost:8080/h2-console`. Log in with:

- JDBC URL: `jdbc:h2:mem:wallet`
- User: `sa`
- Password: *(empty)*

## API

| Method | Path                       | Description                                  | Success |
|--------|----------------------------|----------------------------------------------|---------|
| POST   | `/accounts`                | Create an account                            | `201`   |
| GET    | `/accounts/{id}`           | Get an account and its balance               | `200`   |
| GET    | `/accounts/{id}/transfers` | List an account's transfers, newest first    | `200`   |
| POST   | `/transfers`               | Move money (needs `Idempotency-Key` header)  | `201`   |

### Create an account

```bash
curl -i -X POST http://localhost:8080/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerName": "Alice", "initialBalance": 100.00}'
```

Rules: `ownerName` must not be blank; `initialBalance` must be zero or more, with at most
2 decimal places.

Response `201 Created` (with a `Location: /accounts/1` header):

```json
{
  "id": 1,
  "ownerName": "Alice",
  "balance": 100.00,
  "createdAt": "2026-12-09T10:15:30.123456Z"
}
```

### Get an account

```bash
curl http://localhost:8080/accounts/1
```

Returns the same shape as above, or `404` if the account does not exist.

### Make a transfer

```bash
curl -i -X POST http://localhost:8080/transfers \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7f3c9a2e-order-42" \
  -d '{"fromAccountId": 1, "toAccountId": 2, "amount": 30.00}'
```

Rules: both account ids are required and must be different; `amount` must be greater than
zero, with at most 2 decimal places; the sender must have enough balance. The
`Idempotency-Key` must not be blank and is at most 255 characters. A UUID per transfer is
a good choice.

Response `201 Created`:

```json
{
  "id": 1,
  "fromAccountId": 1,
  "toAccountId": 2,
  "amount": 30.00,
  "status": "COMPLETED",
  "createdAt": "2026-12-09T10:16:02.654321Z"
}
```

**Retrying is safe.** If the network drops and you are not sure the transfer happened, send
the exact same request with the same key again. You get the original transfer back and no
extra money moves. (`30` and `30.00` count as the same amount.)

### List an account's transfers

```bash
curl http://localhost:8080/accounts/1/transfers
```

Returns an array of transfers where the account is the sender or the receiver, newest
first. Returns `[]` if there are none, or `404` if the account does not exist.

## Errors

Every error uses the same JSON body:

```json
{
  "error": "INSUFFICIENT_FUNDS",
  "message": "Account 1 has insufficient funds"
}
```

| Status | `error`                    | When                                                        |
|--------|----------------------------|-------------------------------------------------------------|
| 400    | `VALIDATION_FAILED`        | A field or header breaks a rule (blank, negative, too many decimals...) |
| 400    | `MALFORMED_REQUEST`        | The body is missing or is not valid JSON                    |
| 400    | `MISSING_HEADER`           | `Idempotency-Key` header is missing                         |
| 400    | `INVALID_PARAMETER`        | A path value has the wrong type, e.g. `/accounts/abc`       |
| 400    | `INSUFFICIENT_FUNDS`       | The sender's balance is lower than the amount               |
| 400    | `SAME_ACCOUNT`             | `fromAccountId` and `toAccountId` are the same              |
| 404    | `NOT_FOUND`                | An account id does not exist                                |
| 409    | `IDEMPOTENCY_KEY_CONFLICT` | The key was already used for a different transfer           |

A rejected transfer (any `4xx`) changes no balances and is not stored.

## Project structure

```
src/main/java/com/kxxin/mini_wallet_api/
├── controller/   REST endpoints
├── service/      business logic and transactions
├── repository/   Spring Data JPA repositories
├── entity/       JPA entities (Account, Transfer)
├── dto/          request/response records (entities are never exposed directly)
└── exception/    custom exceptions and one global error handler
```

## Limitations

This is a learning project, not a production wallet:

- Data lives in memory and disappears on restart.
- There is no authentication; anyone can move money between any accounts.
- There is a single currency and no way to deposit, withdraw, or close an account.
- The `Location` header of a new transfer points to `/transfers/{id}`, but that endpoint
  does not exist yet.
