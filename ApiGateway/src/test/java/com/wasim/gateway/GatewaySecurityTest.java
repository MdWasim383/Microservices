package com.wasim.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.config.enabled=false"
})
@AutoConfigureWebTestClient
class GatewaySecurityTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void registrationAndLoginArePublic() {
        webTestClient.post()
                .uri("/auth/register")
                .exchange()
                .expectStatus().is5xxServerError();

        webTestClient.post()
                .uri("/auth/login")
                .exchange()
                .expectStatus().is5xxServerError();
    }

    @Test
    void passwordRecoveryEndpointsArePublic() {
        webTestClient.post()
                .uri("/auth/forgot-password")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"email\":\"person@example.com\"}")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));

        webTestClient.post()
                .uri("/auth/reset-password")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"token\":\"one-time-token\",\"newPassword\":\"long-enough-password\"}")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));

        webTestClient.post()
                .uri("/auth/password-reset")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"token\":\"one-time-token\",\"newPassword\":\"long-enough-password\"}")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));
    }

    @Test
    void browsingEndpointsArePublic() {
        webTestClient.get()
                .uri("/hotels")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));

        webTestClient.get()
                .uri("/ratings")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));

        webTestClient.get()
                .uri("/users/user-1/display-name")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));
    }

    @Test
    void protectedWriteRequiresAnAdminToken() {
        webTestClient.post()
                .uri("/hotels")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post()
                .uri("/hotels/bookings")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post()
                .uri("/ratings")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.get()
                .uri("/users/me")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post()
                .uri("/hotels/bookings/booking-1/checkout")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void razorpayWebhookIsPublicForProviderDelivery() {
        webTestClient.post()
                .uri("/hotels/payments/razorpay/webhook")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));

        webTestClient.get()
                .uri("/hotels/payments/razorpay/config")
                .exchange()
                .expectStatus().value(status ->
                        assertTrue(status != 401 && status != 403));
    }
}
