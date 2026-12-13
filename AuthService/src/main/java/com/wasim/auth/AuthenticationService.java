package com.wasim.auth;

import com.wasim.auth.account.Account;
import com.wasim.auth.account.AccountRepository;
import com.wasim.auth.account.RefreshToken;
import com.wasim.auth.account.RefreshTokenRepository;
import com.wasim.auth.account.Role;
import com.wasim.auth.payload.AuthRequest;
import com.wasim.auth.payload.AuthResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthenticationService {

    private static final long ACCESS_TOKEN_LIFETIME_SECONDS = 900;
    private static final long REFRESH_TOKEN_LIFETIME_SECONDS = 60L * 60 * 24 * 7;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String issuer;

    public AuthenticationService(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${security.jwt.issuer}") String issuer) {
        this(accountRepository, null, passwordEncoder, jwtEncoder, issuer);
    }

    @Autowired
    public AuthenticationService(
            AccountRepository accountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${security.jwt.issuer}") String issuer) {
        this.accountRepository = accountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
    }

    @Transactional
    public AuthResponse register(AuthRequest request) {
        String email = normalizeEmail(request.email());
        validatePasswordLength(request.password());
        if (accountRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        Account account = new Account(
                UUID.randomUUID().toString(), email, passwordEncoder.encode(request.password()), Role.USER, Instant.now());
        return issueToken(accountRepository.save(account));
    }

    @Transactional
    public AuthResponse login(AuthRequest request) {
        String email = normalizeEmail(request.email());
        Instant now = Instant.now();
        Account account = accountRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (account.isLockedAt(now)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            account.registerFailedLogin(now);
            accountRepository.save(account);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        account.registerSuccessfulLogin();
        accountRepository.save(account);
        return issueToken(account);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }
        if (refreshTokenRepository == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh sessions are unavailable");
        }

        String hash = hashRefreshToken(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findById(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        Instant now = Instant.now();
        if (stored.getRevokedAt() != null || stored.getExpiresAt().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }

        Account account = accountRepository.findById(stored.getAccountId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        stored.revoke(now);
        refreshTokenRepository.save(stored);
        return issueToken(account);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || refreshTokenRepository == null) {
            return;
        }
        refreshTokenRepository.findById(hashRefreshToken(rawRefreshToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.revoke(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    public AuthResponse issueToken(Account account) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(ACCESS_TOKEN_LIFETIME_SECONDS);
        List<String> roles = List.of(account.getRole().name());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(account.getId())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", account.getEmail())
                .claim("roles", roles)
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), claims)).getTokenValue();

        String refreshToken = null;
        Instant refreshExpiresAt = null;
        if (refreshTokenRepository != null) {
            byte[] bytes = new byte[48];
            SECURE_RANDOM.nextBytes(bytes);
            refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            refreshExpiresAt = issuedAt.plusSeconds(REFRESH_TOKEN_LIFETIME_SECONDS);
            refreshTokenRepository.save(new RefreshToken(
                    hashRefreshToken(refreshToken), account.getId(), refreshExpiresAt, issuedAt));
        }
        return new AuthResponse(token, "Bearer", expiresAt, refreshToken, refreshExpiresAt,
                account.getId(), account.getEmail(), roles);
    }

    private String hashRefreshToken(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to protect refresh token", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void validatePasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 UTF-8 bytes");
        }
    }
}
