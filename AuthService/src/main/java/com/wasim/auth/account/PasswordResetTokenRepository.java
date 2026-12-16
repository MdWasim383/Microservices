package com.wasim.auth.account;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, String> {

    @Modifying
    @Query("update PasswordResetToken token set token.usedAt = :usedAt "
            + "where token.tokenHash = :tokenHash and token.usedAt is null and token.expiresAt > :usedAt")
    int markUsedIfActive(@Param("tokenHash") String tokenHash, @Param("usedAt") java.time.Instant usedAt);

    @Modifying
    @Query("update PasswordResetToken token set token.usedAt = :usedAt "
            + "where token.accountId = :accountId and token.usedAt is null")
    int markAllUsedForAccount(@Param("accountId") String accountId, @Param("usedAt") java.time.Instant usedAt);

    List<PasswordResetToken> findByAccountIdAndUsedAtIsNull(String accountId);

    Optional<PasswordResetToken> findFirstByAccountIdOrderByCreatedAtDesc(String accountId);
}
