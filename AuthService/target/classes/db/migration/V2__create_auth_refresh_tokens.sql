CREATE TABLE auth_refresh_tokens (
    token_hash VARCHAR(64) NOT NULL,
    account_id VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    revoked_at TIMESTAMP(6),
    PRIMARY KEY (token_hash),
    CONSTRAINT fk_refresh_account FOREIGN KEY (account_id) REFERENCES auth_accounts(id)
);

CREATE INDEX idx_auth_refresh_account ON auth_refresh_tokens(account_id);
CREATE INDEX idx_auth_refresh_expiry ON auth_refresh_tokens(expires_at);

