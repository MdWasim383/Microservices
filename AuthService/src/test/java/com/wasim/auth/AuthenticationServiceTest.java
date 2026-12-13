package com.wasim.auth;

import com.wasim.auth.account.Account;
import com.wasim.auth.account.AccountRepository;
import com.wasim.auth.account.Role;
import com.wasim.auth.payload.AuthRequest;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
