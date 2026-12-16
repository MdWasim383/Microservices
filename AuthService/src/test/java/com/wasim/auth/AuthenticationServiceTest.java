package com.wasim.auth;

import com.wasim.auth.account.Account;
import com.wasim.auth.account.AccountRepository;
import com.wasim.auth.account.PasswordResetToken;
import com.wasim.auth.account.PasswordResetTokenRepository;
import com.wasim.auth.account.RefreshToken;
import com.wasim.auth.account.RefreshTokenRepository;
import com.wasim.auth.account.Role;
import com.wasim.auth.payload.AuthRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    private AuthenticationService authenticationService;

    @BeforeEach
    void setUp() {
        authenticationService = new AuthenticationService(
                accountRepository, passwordEncoder, jwtEncoder, "http://localhost:8086");
        lenient().when(jwtEncoder.encode(any(JwtEncoderParameters.class)))
                .thenReturn(Jwt.withTokenValue("signed-token")
                        .header("alg", "HS256")
                        .subject("account-1")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(900))
                        .build());
    }

    @Test
    void registrationCreatesUserRoleAndReturnsBearerToken() {
        when(accountRepository.existsByEmailIgnoreCase("person@example.com")).thenReturn(false);
        when(passwordEncoder.encode("long-password-123")).thenReturn("bcrypt-hash");
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = authenticationService.register(
                new AuthRequest(" Person@Example.com ", "long-password-123"));

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(accountCaptor.capture());
        Account created = accountCaptor.getValue();
        assertEquals("person@example.com", created.getEmail());
        assertEquals("bcrypt-hash", created.getPasswordHash());
        assertEquals(Role.USER, created.getRole());
        assertEquals("signed-token", result.accessToken());
        assertEquals("Bearer", result.tokenType());
        assertEquals("USER", result.roles().get(0));
    }

    @Test
    void duplicateEmailIsRejected() {
        when(accountRepository.existsByEmailIgnoreCase("person@example.com")).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> authenticationService.register(
                        new AuthRequest("person@example.com", "long-password-123")));

        assertEquals(409, exception.getStatusCode().value());
    }

    @Test
    void loginUsesPasswordHashAndReturnsToken() {
        Account account = new Account(
                "account-1", "person@example.com", "bcrypt-hash", Role.USER, Instant.now());
        when(accountRepository.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("long-password-123", "bcrypt-hash")).thenReturn(true);

        var result = authenticationService.login(
                new AuthRequest("PERSON@example.com", "long-password-123"));

        assertEquals("signed-token", result.accessToken());
        verify(passwordEncoder).matches("long-password-123", "bcrypt-hash");
    }

    @Test
    void invalidLoginReturnsGenericUnauthorizedError() {
        when(accountRepository.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> authenticationService.login(
                        new AuthRequest("person@example.com", "long-password-123")));

        assertEquals(401, exception.getStatusCode().value());
    }

    @Test
    void forgotPasswordReturnsSameMessageForUnknownEmail() {
        ObjectProvider<JavaMailSender> mailSenderProvider = mailSenderProvider();
        AuthenticationService service = new AuthenticationService(
                accountRepository, refreshTokenRepository, passwordResetTokenRepository, passwordEncoder, jwtEncoder,
                mailSenderProvider, "http://localhost:8086", "http://localhost:5173",
                "noreply@example.com", true, 1800, 60);
        when(accountRepository.findByEmailIgnoreCase("unknown@example.com")).thenReturn(Optional.empty());

        assertEquals(
                "If an account exists for that email, a password reset link will be sent shortly.",
                service.requestPasswordReset(" Unknown@Example.com "));
        verify(passwordResetTokenRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void forgotPasswordReportsWhenEmailIsNotConfigured() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> authenticationService.requestPasswordReset("person@example.com"));

        assertEquals(503, exception.getStatusCode().value());
    }

    @Test
    void forgotPasswordEmailsRawTokenButPersistsOnlyItsHash() throws Exception {
        AuthenticationService service = new AuthenticationService(
                accountRepository, refreshTokenRepository, passwordResetTokenRepository, passwordEncoder, jwtEncoder,
                mailSenderProvider(), "http://localhost:8086", "http://localhost:5173",
                "noreply@example.com", true, 1800, 60);
        Account account = new Account(
                "account-1", "person@example.com", "bcrypt-hash", Role.USER, Instant.now());
        when(accountRepository.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.of(account));
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(passwordResetTokenRepository.findFirstByAccountIdOrderByCreatedAtDesc(account.getId()))
                .thenReturn(Optional.empty());

        service.requestPasswordReset("person@example.com");

        ArgumentCaptor<PasswordResetToken> tokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(passwordResetTokenRepository).save(tokenCaptor.capture());
        verify(mailSender).send(messageCaptor.capture());
        String mailText = messageCaptor.getValue().getText();
        String rawToken = mailText.substring(mailText.indexOf("resetToken=") + "resetToken=".length())
                .split("\\s", 2)[0];
        assertNotEquals(rawToken, tokenCaptor.getValue().getTokenHash());
        assertEquals(toHex(MessageDigest.getInstance("SHA-256").digest(
                rawToken.getBytes(StandardCharsets.UTF_8))), tokenCaptor.getValue().getTokenHash());
        assertEquals(64, tokenCaptor.getValue().getTokenHash().length());
        assertEquals("person@example.com", messageCaptor.getValue().getTo()[0]);
    }

    @Test
    void passwordResetHashesTokenUpdatesPasswordAndRevokesRefreshSessions() throws Exception {
        ObjectProvider<JavaMailSender> mailSenderProvider = mailSenderProvider();
        AuthenticationService service = new AuthenticationService(
                accountRepository, refreshTokenRepository, passwordResetTokenRepository, passwordEncoder, jwtEncoder,
                mailSenderProvider, "http://localhost:8086", "http://localhost:5173",
                "noreply@example.com", true, 1800, 60);
        String rawToken = "one-time-reset-token";
        String tokenHash = toHex(MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        Account account = new Account(
                "account-1", "person@example.com", "old-hash", Role.USER, Instant.now());
        PasswordResetToken resetToken = new PasswordResetToken(
                tokenHash, account.getId(), Instant.now().plusSeconds(1800), Instant.now());
        RefreshToken refreshToken = new RefreshToken("refresh-hash", account.getId(),
                Instant.now().plusSeconds(3600), Instant.now());
        when(passwordResetTokenRepository.findById(tokenHash)).thenReturn(Optional.of(resetToken));
        when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        when(passwordResetTokenRepository.markUsedIfActive(org.mockito.ArgumentMatchers.eq(tokenHash), any()))
                .thenReturn(1);
        when(passwordEncoder.encode("new-password-value")).thenReturn("new-password-hash");
        when(refreshTokenRepository.findByAccountIdAndRevokedAtIsNull(account.getId()))
                .thenReturn(List.of(refreshToken));

        service.resetPassword(rawToken, "new-password-value");

        assertEquals("new-password-hash", account.getPasswordHash());
        org.mockito.Mockito.verify(passwordResetTokenRepository)
                .markUsedIfActive(org.mockito.ArgumentMatchers.eq(tokenHash), any());
        org.mockito.Mockito.verify(passwordResetTokenRepository)
                .markAllUsedForAccount(org.mockito.ArgumentMatchers.eq(account.getId()), any());
        verify(refreshTokenRepository).saveAll(List.of(refreshToken));
        org.junit.jupiter.api.Assertions.assertNotNull(refreshToken.getRevokedAt());
    }

    private String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(String.format("%02x", value));
        }
        return result.toString();
    }

    private ObjectProvider<JavaMailSender> mailSenderProvider() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("mailSender", mailSender);
        return beanFactory.getBeanProvider(JavaMailSender.class);
    }
}
