package com.wasim.auth.payload;

import java.time.Instant;
import java.util.List;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        String refreshToken,
        Instant refreshExpiresAt,
        String accountId,
        String email,
        List<String> roles) {
}