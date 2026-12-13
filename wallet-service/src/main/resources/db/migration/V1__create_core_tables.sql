-- 1. USERS
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) UNIQUE NOT NULL,
    phone VARCHAR(15) UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'BLOCKED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. WALLETS
CREATE TABLE wallets (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT UNIQUE REFERENCES users(id),
    balance NUMERIC(19,2) NOT NULL DEFAULT 0,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'FROZEN')),
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_wallet_balance CHECK (is_system OR balance >= 0),
    CONSTRAINT chk_wallet_owner CHECK (is_system = (user_id IS NULL))
);

-- Only one SYSTEM wallet is allowed
CREATE UNIQUE INDEX uq_system_wallet
ON wallets (is_system)
WHERE is_system = TRUE;

-- 3. TRANSACTIONS
CREATE TABLE transactions (
    id BIGSERIAL PRIMARY KEY,
    reference_id VARCHAR(40) UNIQUE NOT NULL,
    type VARCHAR(20) NOT NULL
        CHECK (type IN ('ADD_MONEY', 'TRANSFER', 'WITHDRAW', 'REFUND')),
    status VARCHAR(20) NOT NULL
        CHECK (status IN ('INITIATED', 'PENDING', 'SUCCESS', 'FAILED')),
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    from_wallet_id BIGINT REFERENCES wallets(id),
    to_wallet_id BIGINT REFERENCES wallets(id),
    initiated_by BIGINT NOT NULL REFERENCES users(id),
    idempotency_key VARCHAR(80) NOT NULL,
    gateway_ref VARCHAR(60),
    failure_reason VARCHAR(255),
    remark VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_user_idempotency UNIQUE (initiated_by, idempotency_key),
    CONSTRAINT chk_no_self_transfer CHECK (from_wallet_id <> to_wallet_id)
);

CREATE INDEX idx_transactions_from_wallet
ON transactions (from_wallet_id, created_at);

CREATE INDEX idx_transactions_to_wallet
ON transactions (to_wallet_id, created_at);

CREATE INDEX idx_transactions_status
ON transactions (status, created_at);

-- 4. LEDGER ENTRIES
CREATE TABLE ledger_entries (
    id BIGSERIAL PRIMARY KEY,
    transaction_id BIGINT NOT NULL REFERENCES transactions(id),
    wallet_id BIGINT NOT NULL REFERENCES wallets(id),
    entry_type VARCHAR(10) NOT NULL
        CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(19,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ledger_wallet_created
ON ledger_entries (wallet_id, created_at);

CREATE INDEX idx_ledger_transaction
ON ledger_entries (transaction_id);

-- 5. TRANSFER RULES
CREATE TABLE transfer_rules (
    id BIGSERIAL PRIMARY KEY,
    rule_type VARCHAR(30) NOT NULL UNIQUE
        CHECK (rule_type IN ('PER_TXN_LIMIT', 'DAILY_LIMIT', 'MIN_BALANCE')),
    value NUMERIC(19,2) NOT NULL CHECK (value >= 0),
    active BOOLEAN NOT NULL DEFAULT TRUE
);

-- 6. BANK ACCOUNTS
CREATE TABLE bank_accounts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    holder_name VARCHAR(100) NOT NULL,
    account_number_masked VARCHAR(20) NOT NULL,
    ifsc VARCHAR(15) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_bank_accounts_user
ON bank_accounts (user_id);