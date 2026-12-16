package com.wasim.auth;

import com.wasim.auth.account.Account;
import com.wasim.auth.account.AccountRepository;
import com.wasim.auth.account.PasswordResetToken;
import com.wasim.auth.account.PasswordResetTokenRepository;
import com.wasim.auth.account.RefreshToken;
import com.wasim.auth.account.RefreshTokenRepository;
import com.wasim.auth.account.Role;
import com.wasim.auth.payload.AuthRequest;
import com.wasim.auth.payload.AuthResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthenticationService {

    private static final long ACCESS_TOKEN_LIFETIME_SECONDS = 900;
    private static final long REFRESH_TOKEN_LIFETIME_SECONDS = 60L * 60 * 24 * 7;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Logger LOGGER = LoggerFactory.getLogger(AuthenticationService.class);
    private static final String PASSWORD_RESET_MESSAGE =
            "If an account exists for that email, a password reset link will be sent shortly.";

    private final AccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final JavaMailSender mailSender;
    private final String passwordResetFrontendUrl;
    private final String passwordResetFrom;
    private final boolean passwordResetMailEnabled;
    private final long passwordResetExpirySeconds;
    private final long passwordResetCooldownSeconds;

    public AuthenticationService(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${security.jwt.issuer}") String issuer) {
        this(accountRepository, null, null, passwordEncoder, jwtEncoder, (JavaMailSender) null, issuer,
                "http://localhost:5173", "noreply@example.com", false, 1800, 60);
    }

    @Autowired
    public AuthenticationService(
            AccountRepository accountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${security.jwt.issuer}") String issuer,
            @Value("${auth.password-reset.frontend-url:http://localhost:5173}") String passwordResetFrontendUrl,
            @Value("${auth.password-reset.from:noreply@example.com}") String passwordResetFrom,
            @Value("${auth.password-reset.mail-enabled:false}") boolean passwordResetMailEnabled,
            @Value("${auth.password-reset.expiry-seconds:1800}") long passwordResetExpirySeconds,
            @Value("${auth.password-reset.cooldown-seconds:60}") long passwordResetCooldownSeconds) {
        this(accountRepository, refreshTokenRepository, passwordResetTokenRepository, passwordEncoder,
                jwtEncoder, mailSenderProvider.getIfAvailable(), issuer, passwordResetFrontendUrl,
                passwordResetFrom, passwordResetMailEnabled, passwordResetExpirySeconds,
                passwordResetCooldownSeconds);
    }

    private AuthenticationService(
            AccountRepository accountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            JavaMailSender mailSender,
            String issuer,
            String passwordResetFrontendUrl,
            String passwordResetFrom,
            boolean passwordResetMailEnabled,
            long passwordResetExpirySeconds,
            long passwordResetCooldownSeconds) {
        this.accountRepository = accountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.mailSender = mailSender;
        this.passwordResetFrontendUrl = passwordResetFrontendUrl;
        this.passwordResetFrom = passwordResetFrom;
        this.passwordResetMailEnabled = passwordResetMailEnabled;
        this.passwordResetExpirySeconds = passwordResetExpirySeconds;
        this.passwordResetCooldownSeconds = passwordResetCooldownSeconds;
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
    public String requestPasswordReset(String rawEmail) {
        if (!passwordResetMailEnabled || mailSender == null || passwordResetTokenRepository == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Password recovery email is not configured");
        }
        String email = normalizeEmail(rawEmail);
        Optional<Account> accountOptional = accountRepository.findByEmailIgnoreCase(email);
        if (accountOptional.isEmpty()) {
            return PASSWORD_RESET_MESSAGE;
        }

        Account account = accountRepository.findByIdForUpdate(accountOptional.get().getId())
                .orElseThrow(this::invalidPasswordResetToken);
        Instant now = Instant.now();
        Optional<PasswordResetToken> latest =
                passwordResetTokenRepository.findFirstByAccountIdOrderByCreatedAtDesc(account.getId());
        if (latest.isPresent()
                && latest.get().getCreatedAt().plusSeconds(passwordResetCooldownSeconds).isAfter(now)) {
            return PASSWORD_RESET_MESSAGE;
        }

        passwordResetTokenRepository.markAllUsedForAccount(account.getId(), now);

        String rawToken = generatePasswordResetToken();
        passwordResetTokenRepository.save(new PasswordResetToken(
                hashToken(rawToken), account.getId(), now.plusSeconds(passwordResetExpirySeconds), now));
        String resetUrl = UriComponentsBuilder.fromUriString(passwordResetFrontendUrl)
                .replaceQueryParam("resetToken")
                .queryParam("resetToken", rawToken)
                .build()
                .encode()
                .toUriString();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(passwordResetFrom);
        message.setTo(account.getEmail());
        message.setSubject("Reset your Stayfinder password");
        message.setText("We received a request to reset your Stayfinder password.\n\n"
                + "Use this one-time link within " + Math.max(1, passwordResetExpirySeconds / 60)
                + " minutes:\n" + resetUrl + "\n\n"
                + "If you did not request this, you can ignore this email.");
        Runnable deliverEmail = () -> {
            try {
                mailSender.send(message);
            } catch (MailException exception) {
                LOGGER.error("Unable to deliver password reset email for account {}", account.getId(), exception);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliverEmail.run();
                }
            });
        } else {
            deliverEmail.run();
        }
        return PASSWORD_RESET_MESSAGE;
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        validatePasswordLength(newPassword);
        if (passwordResetTokenRepository == null || rawToken == null || rawToken.isBlank()) {
            throw invalidPasswordResetToken();
        }
        String tokenHash = hashToken(rawToken);
        PasswordResetToken resetToken = passwordResetTokenRepository.findById(tokenHash)
                .orElseThrow(this::invalidPasswordResetToken);
        Account account = accountRepository.findByIdForUpdate(resetToken.getAccountId())
                .orElseThrow(this::invalidPasswordResetToken);
        Instant now = Instant.now();
        if (passwordResetTokenRepository.markUsedIfActive(tokenHash, now) != 1) {
            throw invalidPasswordResetToken();
        }
        account.resetPassword(passwordEncoder.encode(newPassword));
        accountRepository.save(account);
        passwordResetTokenRepository.markAllUsedForAccount(account.getId(), now);
        if (refreshTokenRepository != null) {
            List<RefreshToken> activeRefreshTokens =
                    refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(account.getId());
            activeRefreshTokens.forEach(token -> token.revoke(now));
            refreshTokenRepository.saveAll(activeRefreshTokens);
        }
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }
        if (refreshTokenRepository == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh sessions are unavailable");
        }

        String hash = hashToken(rawRefreshToken);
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
        refreshTokenRepository.findById(hashToken(rawRefreshToken)).ifPresent(token -> {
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
                    hashToken(refreshToken), account.getId(), refreshExpiresAt, issuedAt));
        }
        return new AuthResponse(token, "Bearer", expiresAt, refreshToken, refreshExpiresAt,
                account.getId(), account.getEmail(), roles);
    }

    private String hashToken(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Unable to protect authentication token", exception);
        }
    }

    private String generatePasswordResetToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private ResponseStatusException invalidPasswordResetToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired password reset link");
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
