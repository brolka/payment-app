CREATE TABLE users
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_name    VARCHAR(50)  NOT NULL,
    last_name     VARCHAR(50)  NOT NULL,
    email         VARCHAR(255) NOT NULL UNIQUE,
    phone_number  VARCHAR(16)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL
);

CREATE TABLE currencies
(
    code                CHAR(3) PRIMARY KEY,
    fraction_digits     SMALLINT       NOT NULL CHECK (fraction_digits BETWEEN 0 AND 4),
    default_daily_limit NUMERIC(19, 4) NOT NULL CHECK (default_daily_limit > 0),
    max_daily_limit     NUMERIC(19, 4) NOT NULL,
    CHECK (max_daily_limit >= default_daily_limit)
);

CREATE TABLE accounts
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_number VARCHAR(24)    NOT NULL UNIQUE,
    status         VARCHAR(20)    NOT NULL CHECK (status IN ('ACTIVE', 'CLOSED')),
    balance        NUMERIC(19, 4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    daily_limit    NUMERIC(19, 4) NOT NULL CHECK (daily_limit > 0),
    user_id        BIGINT         NOT NULL REFERENCES users (id),
    currency       CHAR(3)        NOT NULL REFERENCES currencies (code),
    created_at     TIMESTAMPTZ    NOT NULL,
    UNIQUE (id, currency),
    UNIQUE (user_id, currency)
);

CREATE TABLE transfers
(
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sender_account_id   BIGINT         NOT NULL,
    receiver_account_id BIGINT         NOT NULL,
    amount              NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency            CHAR(3)        NOT NULL REFERENCES currencies (code),
    title               VARCHAR(35),
    idempotency_key     VARCHAR(100)   NOT NULL,
    request_hash        CHAR(64)       NOT NULL,
    created_at          TIMESTAMPTZ    NOT NULL,
    CHECK (sender_account_id <> receiver_account_id),
    UNIQUE (sender_account_id, idempotency_key),
    FOREIGN KEY (sender_account_id, currency) REFERENCES accounts (id, currency),
    FOREIGN KEY (receiver_account_id, currency) REFERENCES accounts (id, currency)
);

CREATE TABLE deposits
(
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id      BIGINT         NOT NULL REFERENCES accounts (id),
    amount          NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    idempotency_key VARCHAR(100)   NOT NULL,
    request_hash    CHAR(64)       NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    UNIQUE (account_id, idempotency_key)
);

CREATE INDEX idx_transfers_sender_created ON transfers (sender_account_id, created_at);
CREATE INDEX idx_transfers_receiver_created ON transfers (receiver_account_id, created_at);