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
- A user can see their transfer history (sent and received), paginated, newest first
- A user can change the daily limit of each of their accounts
- A user can close an account if its balance is 0

## Business rules
- Only regular users; no admin role
- Accounts are never deleted, their status is ACTIVE or CLOSED
- A closed account cannot send or receive deposits or receive deposits
- Supported currencies: PLN, EUR, USD, GBP, CHF, JPY (configurable)
- Minimum amount: the smallest unit of the currency (ISO 4217); amounts with more decimal places are rejected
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

## Non-functional requirements
- **Consistency**: a balance can never be negative; a transfer debits the sender and credits the receiver in one 
  database transaction
- **Concurrency**: concurrent transfers from the same account must not exceed the balance or the daily limit (pessimistic locking)
- **Idempotency**: a transfer or deposit sent twice with the same Idempotency-Key is executed only once
- **Money precision**: amounts use BigDecimal in Java and NUMERIC in the database
- **Security**: passwords hashed with BCrypt; stateless authentication with JWT; users can only access their own accounts
- **Auditability**: transfers and accounts are never deleted
- **Testability**: integrations tests run against a real PostgreSQL (Testcontainers)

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
  UNIQUE (user_id, currency)
);

CREATE TABLE transfers (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  sender_account_id    BIGINT NOT NULL REFERENCES accounts(id),
  receiver_account_id  BIGINT NOT NULL REFERENCES accounts(id),
  amount               NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  currency             CHAR(3) NOT NULL REFERENCES currencies(code),
  title                VARCHAR(35),
  idempotency_key      VARCHAR(100) NOT NULL,
  created_at           TIMESTAMPTZ NOT NULL,
  CHECK (sender_account_id <> receiver_account_id),
  UNIQUE (sender_account_id, idempotency_key)
);
  
CREATE TABLE deposits (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  account_id           BIGINT NOT NULL REFERENCES accounts(id),
  amount               NUMERIC(19,4) NOT NULL CHECK (amount > 0),
  idempotency_key      VARCHAR(100) NOT NULL,
  created_at           TIMESTAMPTZ NOT NULL,
  UNIQUE (account_id, idempotency_key)
);

CREATE INDEX idx_transfers_sender_created ON transfers (sender_account_id, created_at);
CREATE INDEX idx_transfers_receiver_created ON transfers (receiver_account_id, created_at);
```


  
