package com.wasim.auth.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {
    List<RefreshToken> findByAccountIdAndRevokedAtIsNull(String accountId);
    long deleteByExpiresAtBefore(Instant expiresAt);
}

