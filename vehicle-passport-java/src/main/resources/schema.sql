-- Vehicle Passport database (MySQL 8).
-- Spring Boot runs this file automatically every time the app starts,
-- so every statement is written to be safe to run again and again.

-- Approved issuers (the "allow-list"). Only these MetaMask addresses may write records.
CREATE TABLE IF NOT EXISTS issuers (
    address VARCHAR(42)  NOT NULL PRIMARY KEY,
    name    VARCHAR(120) NOT NULL
);

-- The "head" of the ledger: how many entries exist and the hash of the newest one.
-- Exactly one row. It is locked while a record is appended, so two writers
-- can never create two entries pointing at the same previous hash.
CREATE TABLE IF NOT EXISTS ledger_head (
    id        TINYINT  NOT NULL PRIMARY KEY,
    height    BIGINT   NOT NULL,
    last_hash CHAR(66) NOT NULL
);

INSERT IGNORE INTO ledger_head (id, height, last_hash)
VALUES (1, 0, '0x0000000000000000000000000000000000000000000000000000000000000000');

-- The append-only ledger. Rows are only ever INSERTed, never updated or deleted by the app.
-- Each row stores the hash of the previous row (prev_hash) and its own hash (entry_hash),
-- so changing any old row breaks every hash after it.
CREATE TABLE IF NOT EXISTS ledger_entries (
    id             BIGINT       NOT NULL PRIMARY KEY,   -- position in the ledger: 1, 2, 3, ...
    vin_hash       CHAR(66)     NOT NULL,               -- keccak256 of the VIN, the real VIN is never stored
    idx            INT          NOT NULL,               -- position inside the vehicle timeline, starting at 0
    km             BIGINT       NOT NULL,
    issuer         VARCHAR(42)  NOT NULL,
    evidence_hash  CHAR(66)     NOT NULL,
    flagged        BOOLEAN      NOT NULL,               -- lower than an earlier verified reading
    is_correction  BOOLEAN      NOT NULL,
    corrects_index INT          NOT NULL,
    created_at     BIGINT       NOT NULL,               -- server time, unix seconds
    issued_at      BIGINT       NOT NULL,               -- time the issuer signed, unix seconds
    signature      VARCHAR(140) NOT NULL,               -- MetaMask signature, or SEED-n for the demo seed data
    prev_hash      CHAR(66)     NOT NULL,
    entry_hash     CHAR(66)     NOT NULL,
    UNIQUE KEY uq_vin_idx (vin_hash, idx),
    UNIQUE KEY uq_signature (signature),
    CONSTRAINT fk_entry_issuer FOREIGN KEY (issuer) REFERENCES issuers (address)
);
