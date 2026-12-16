package com.wasim.auth;

import com.wasim.auth.config.SecurityConfig;
import com.wasim.auth.controller.AuthController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthenticationService authenticationService;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void forgotPasswordIsPublic() throws Exception {
        when(authenticationService.requestPasswordReset("person@example.com"))
                .thenReturn("If an account exists for that email, a password reset link will be sent shortly.");

        mockMvc.perform(post("/auth/forgot-password")
                        .contentType("application/json")
                        .content("{\"email\":\"person@example.com\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).requestPasswordReset("person@example.com");
    }

    @Test
    void resetPasswordIsPublic() throws Exception {
        mockMvc.perform(post("/auth/reset-password")
                        .contentType("application/json")
                        .content("{\"token\":\"one-time-token\",\"newPassword\":\"long-enough-password\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).resetPassword("one-time-token", "long-enough-password");
    }

    @Test
    void passwordResetAliasIsPublic() throws Exception {
        mockMvc.perform(post("/auth/password-reset")
                        .contentType("application/json")
                        .content("{\"token\":\"one-time-token\",\"newPassword\":\"long-enough-password\"}"))
                .andExpect(status().isOk());

        verify(authenticationService).resetPassword("one-time-token", "long-enough-password");
    }
}
