CREATE TABLE auth_password_reset_tokens (
    token_hash VARCHAR(64) NOT NULL,
    account_id VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    used_at TIMESTAMP(6),
    PRIMARY KEY (token_hash),
    CONSTRAINT fk_password_reset_account FOREIGN KEY (account_id)
        REFERENCES auth_accounts(id)
);

CREATE INDEX idx_password_reset_account_created
    ON auth_password_reset_tokens(account_id, created_at);
CREATE INDEX idx_password_reset_expiry
    ON auth_password_reset_tokens(expires_at);
