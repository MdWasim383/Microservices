package com.wasim.auth.config;

import com.wasim.auth.account.Account;
import com.wasim.auth.account.AccountRepository;
import com.wasim.auth.account.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminAccountInitializer(
            AccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            @Value("${auth.admin.email:}") String adminEmail,
            @Value("${auth.admin.password:}") String adminPassword) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail.isBlank() && adminPassword.isBlank()) {
            return;
        }
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException("AUTH_ADMIN_EMAIL and AUTH_ADMIN_PASSWORD must be set together");
        }
        if (adminPassword.length() < 12
                || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Bootstrap admin password must be 12-72 UTF-8 bytes");
        }

        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (!accountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            accountRepository.save(new Account(
                    UUID.randomUUID().toString(),
                    normalizedEmail,
                    passwordEncoder.encode(adminPassword),
                    Role.ADMIN,
                    Instant.now()));
        }
    }
}
