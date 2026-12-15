# Payment App: Design

## Overview
A REST API for money transfers between users. Users register, open accounts in supported currencies, 
deposit money and send transfers to other users by phone number.

## Functional requirements
- A user can register with name, email, phone number, password and optionally the currency of their first account. If 
  no currency is given, the first account is created in the default currency (configurable)
- A user can log in and receives a JWT
- A user can open further accounts in other supported currencies, at most one per currency
- A user can see their accounts and balances
- A user can deposit money into their own account (simulated)
- A user can send a transfer to another user by phone number and currency, with an optional title
- A user can see their transfer history (sent and received), paginated, ordered by created_at DESC, id DESC
- A user can change the daily limit of each of their accounts
- A user can close an account if its balance is 0

## Business rules
- Only regular users; no admin role
- Accounts are never deleted, their status is ACTIVE or CLOSED
- A closed account cannot send or receive transfers, or receive deposits
- Supported currencies: PLN, EUR, USD, GBP, CHF, JPY (configurable)
- Minimum amount: the smallest unit of the currency (ISO 4217); amounts with more decimal places are rejected
- Amounts are validated against the currency's fraction digits in the application before saving
- Transfers only between different users, in the same currency; no currency exchange
- The receiver is found by phone number and currency
- Users can only use their own accounts 
- Daily limit per account for outgoing transfers; default and maximum per currency (configurable)
- The day resets at midnight in a configured time zone (Europe/Warsaw); timestamps are stored in UTC
- No limit on the number of transfers per day and no maximum per transfer (the total is limited by the daily limit)
- No limits on deposits (technical validation only)
- Transfer title: optional, max. 35 characters
- Sender and receiver see each other's name and phone number
- Password: 8-72 characters, no composition rules
- Transfers are synchronous: either completed or rejected (rejected transfers are not stored)

## Out of scope
- Admin features, KYC, address, AML checks
- Changing email, phone number or name
- Email/SMS verification

## Possible extensions
- Transfers between own accounts with currency exchange (exchange rates from an external API)
- Publishing TransferCompleted events to Kafka via the transactional outbox
- Changing profile data with verification and re-authentication
- Changing a currency's max_daily_limit is done by a Flyway migration that also lowers account limits above the new maximum. A future admin endpoint would lock the currency row
  (SELECT... FOR UPDATE) so that limits changes and account updates are serialized
- A separate public UUID (database id exposed in the API)

## Non-functional requirements
- **Consistency**: a balance can never be negative; a transfer debits the sender and credits the receiver in one 
  database transaction
- **Concurrency**: concurrent transfers from the same account must not exceed the balance or the daily limit (pessimistic locking with locks taken in ascending account ID order)
- **Idempotency**: a transfer or deposit sent twice with the same Idempotency-Key is executed only once
- **Money precision**: amounts use BigDecimal in Java and NUMERIC in the database
- **Security**: passwords hashed with BCrypt; stateless authentication with JWT; users can only access their own accounts
- **Auditability**: transfers and accounts are never deleted
- **Testability**: integration tests run against a real PostgreSQL (Testcontainers)
- **Time handling**: `created_at` is set by the application using `java.time.Clock`. Timestamps are stored as UTC Instants. Daily limits are calculated for the calendar day
  in the Europe/Warsaw time zone

## Data model

### Relationships
- A user can have many accounts (one per currency)
- A currency is used by many accounts and transfers
- A transfer has one sender account and one receiver account
- An account has many deposits

### Tables
```sql
CREATE TABLE users ( 
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  first_name           VARCHAR(50) NOT NULL,
  last_name            VARCHAR(50) NOT NULL,
  email                VARCHAR(255) NOT NULL UNIQUE,
  phone_number         VARCHAR(16) NOT NULL UNIQUE,
  password_hash        VARCHAR(100) NOT NULL,
  created_at           TIMESTAMPTZ NOT NULL
);

CREATE TABLE currencies (
  code                 CHAR(3) PRIMARY KEY,
  fraction_digits      SMALLINT NOT NULL CHECK (fraction_digits BETWEEN 0 AND 4),
  default_daily_limit  NUMERIC(19,4) NOT NULL CHECK (default_daily_limit > 0),
  max_daily_limit      NUMERIC(19,4) NOT NULL,
  CHECK (max_daily_limit >= default_daily_limit)
);

CREATE TABLE accounts (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  account_number       VARCHAR(24) NOT NULL UNIQUE,
  status               VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'CLOSED')),
  balance              NUMERIC(19,4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
  daily_limit          NUMERIC(19,4) NOT NULL CHECK (daily_limit > 0),
  user_id              BIGINT NOT NULL REFERENCES users(id),
  currency             CHAR(3) NOT NULL REFERENCES currencies(code),
  created_at           TIMESTAMPTZ NOT NULL,
  UNIQUE (id, currency),
  UNIQUE (user_id, currency)
);

CREATE TABLE transfers (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  sender_account_id    BIGINT NOT NULL,
  receiver_account_id  BIGINT NOT NULL,
  amount               NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  currency             CHAR(3) NOT NULL REFERENCES currencies(code),
  title                VARCHAR(35),
  idempotency_key      VARCHAR(100) NOT NULL,
  request_hash         CHAR(64) NOT NULL,
  created_at           TIMESTAMPTZ NOT NULL,
  CHECK (sender_account_id <> receiver_account_id),
  UNIQUE (sender_account_id, idempotency_key),
  FOREIGN KEY (sender_account_id, currency) REFERENCES accounts(id, currency),
  FOREIGN KEY (receiver_account_id, currency) REFERENCES accounts(id, currency)
);
  
CREATE TABLE deposits (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  account_id           BIGINT NOT NULL REFERENCES accounts(id),
  amount               NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  idempotency_key      VARCHAR(100) NOT NULL,
  request_hash         CHAR(64) NOT NULL,
  created_at           TIMESTAMPTZ NOT NULL,
  UNIQUE (account_id, idempotency_key)
);

CREATE INDEX idx_transfers_sender_created ON transfers (sender_account_id, created_at);
CREATE INDEX idx_transfers_receiver_created ON transfers (receiver_account_id, created_at);
```

## API

| #  | Action             | Method | Path                               | Auth                  | Request                                                                | Response                                            | Status codes                      |
|----|--------------------|--------|------------------------------------|-----------------------|------------------------------------------------------------------------|-----------------------------------------------------|-----------------------------------|
| 1  | register           | POST   | /auth/register                     | public                | firstName, lastName, email, phoneNumber, password, currency (optional) | user + account                                      | 201, 400, 409, 422                |
| 2  | login              | POST   | /auth/login                        | public                | email, password                                                        | JWT access token                                    | 200, 400, 401                     |
| 3  | openAccount        | POST   | /accounts                          | JWT                   | currency                                                               | account                                             | 201, 400, 401, 409, 422           |
| 4  | getAccounts        | GET    | /accounts                          | JWT                   | –                                                                      | list of accounts (with balances)                    | 200, 401                          |
| 5  | deposit            | POST   | /accounts/{accountNumber}/deposits | JWT + Idempotency-Key | amount                                                                 | deposit                                             | 201, 400, 401, 404, 422           |
| 6  | sendTransfer       | POST   | /transfers                         | JWT + Idempotency-Key | receiverPhone, currency, amount, title (optional)                      | transfer                                            | 201, 200, 400, 401, 404, 409, 422 |
| 7  | getTransferHistory | GET    | /transfers?page=0&size=20          | JWT                   | – (query: page, size)                                                  | page of transfers (sent and received, newest first) | 200, 400, 401                     |
| 8  | changeLimit        | PATCH  | /accounts/{accountNumber}          | JWT                   | dailyLimit (only)                                                      | account                                             | 200, 400, 401, 404, 422           |
| 9  | closeAccount       | POST   | /accounts/{accountNumber}/close    | JWT                   | -                                                                      | account                                             | 200, 401, 404, 422                |

- All endpoints except `/auth/**` require a JWT in the `Authorization: Bearer <token>` header
- The user is always taken from the JWT (never from the request body)
- Idempotency: the same Idempotency-Key with the same request returns the existing result (200), with different request: 409.
  Keys are unique per operation type and account (per sender account for transfers, per account for deposits). Concurrent requests with the same Idempotency-Key are
  serialized by account lock; the UNIQUE constraint is the final safeguard
- Ownership: every endpoint with {accountNumber} loads the account by number and owner; an account that doesn't exist or belongs to another user returns 404
- 409 means a conflict with existing data (email or phone number already registered, Idempotency-Key reused for a different request, account in this currency already exists); 
  422 means a business rule is violated (insufficient funds, daily limit exceeded, closed account)
- Any endpoint may return 500 or 503 on server errors

## Decisions and trade-offs

### Pessimistic locking for transfers
- **Decision:** both accounts (sender and receiver) are locked with SELECT ... FOR UPDATE, in ascending account ID order.
- **Alternatives:** optimistic locking with retry; atomic UPDATE with a condition.
- **Why:** the daily limit needs the sum of today's transfers; with a lock on the sender's account, this check is safe without retry logic. A fixed lock order prevents deadlocks.

### Balance column instead of a full ledger
- **Decision:** the balance is stored as a column in `accounts`; the `transfers` and `deposits` tables keep the history.
- **Alternatives:** a double-entry ledger (`ledger_entries`), with the balance calculated from the entries.
- **Why:** the `transfers` and `deposits` tables store all the data needed for the history. The balance column is fast to read, and it's the row that gets locked. A full ledger would add a complete, self-checking audit trail; it's a possible extension.

### Synchronous transfers instead of asynchronous processing with Kafka
- **Decision:** a transfer is executed synchronously in one request: it is either completed or rejected.
- **Alternatives:** asynchronous processing with Kafka and statuses (PENDING, COMPLETED, FAILED).
- **Why:** sender and receiver are in the same database, so one ACID transaction is enough, and the result is immediately consistent. Asynchronous processing makes sense when a slow or external system is involved.

### Phone number as an alias; internally, transfers go from account to account
- **Decision:** the sender identifies the receiver by phone number and currency; the transfer is stored with account IDs.
- **Alternatives:** the receiver's account number in the request.
- **Why:** a phone number is user-friendly. Because transfers are stored with account IDs, the history stays correct even if a phone number changes.

### One account per currency, no currency exchange in the MVP
- **Decision:** a user has at most one account per currency; transfers only in the same currency.
- **Alternatives:** several accounts per currency; transfers with currency exchange.
- **Why:** no currency exchange keeps the API simpler; currency exchange is a possible future feature. The sender's account is found by user + currency, which removes the IDOR risk.

### Idempotency-Key unique per account, plus request_hash
- **Decision:** the key is unique per account (sender account for transfers, account for deposits), and a hash of the request is stored with it.
- **Alternatives:** a globally unique key; no request hash.
- **Why:** per account, keys of different users can't collide. With the hash, the same key with a different request returns 409 instead of silently returning the old transfer.

### Accounts are never deleted: status CLOSED with POST /close instead of DELETE
- **Decision:** closing an account sets its status to CLOSED; the action is `POST /accounts/{accountNumber}/close`.
- **Alternatives:** `DELETE /accounts/{accountNumber}`; `PATCH` with a status field.
- **Why:** accounts are kept to preserve a full audit trail, and transfers reference them. A dedicated action lets the user perform only the allowed operation, with its own rules (balance must be 0); the user can't set a random status.

### ISO code as the primary key of currencies
- **Decision:** `currencies.code` (e.g. `PLN`) is the primary key.
- **Alternatives:** a technical pk `id` with a unique `code`.
- **Why:** the ISO code is a natural key: unique and stable. A technical id would bring no advantage, and foreign keys stay readable (`PLN` instead of `3`).

### Composite foreign keys: the same-currency rule enforced by the database
- **Decision:** `transfers` references `accounts (id, currency)` for both the sender and the receiver.
- **Alternatives:** checking the currency only in the service.
- **Why:** this ensures that transfers between accounts with different currencies aren't possible. Without the foreign keys, it would only be enforced in the application code.
