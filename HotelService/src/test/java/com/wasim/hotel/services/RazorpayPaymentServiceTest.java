package com.wasim.hotel.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wasim.hotel.payload.RazorpayCheckoutOrderResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class RazorpayPaymentServiceTest {

    private static final String WEBHOOK_SECRET = "webhook_test_secret";

    @Test
    void createsInrOrderFromServerCalculatedBookingTotal() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RoomBookingService bookings = mock(RoomBookingService.class);
        CheckoutDetails checkout = new CheckoutDetails(
                "booking-1", "guest@example.com", "Taj Hotel", "Deluxe",
                new BigDecimal("125.00"), 2, LocalDate.parse("2027-01-01"),
                LocalDate.parse("2027-01-04"), "attempt-1", null);
        when(bookings.beginCheckout("guest-1", "booking-1")).thenReturn(checkout);
        server.expect(requestTo("https://api.razorpay.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic a2V5X2lkOmtleV9zZWNyZXQ="))
                .andExpect(content().json("""
                        {"amount":75000,"currency":"INR","receipt":"attempt-1",
                         "notes":{"booking_id":"booking-1","payment_attempt":"attempt-1"}}
                        """))
                .andRespond(withSuccess(
                        "{\"id\":\"order_test_1\",\"amount\":75000,\"currency\":\"INR\"}",
                        MediaType.APPLICATION_JSON));
        RazorpayPaymentService service = new RazorpayPaymentService(
                builder.baseUrl("https://api.razorpay.com/v1").build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);

        RazorpayCheckoutOrderResponse response =
                service.createCheckout("guest-1", "booking-1");

        assertEquals("key_id", response.keyId());
        assertEquals("order_test_1", response.orderId());
        assertEquals(75000, response.amount());
        assertEquals("INR", response.currency());
        assertEquals("guest@example.com", response.prefillEmail());
        verify(bookings).saveRazorpayOrder("booking-1", "attempt-1", "order_test_1");
        server.verify();
    }

    @Test
    void recoversExistingOrderAfterDuplicateCreateResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RoomBookingService bookings = mock(RoomBookingService.class);
        CheckoutDetails checkout = new CheckoutDetails(
                "booking-1", "guest@example.com", "Taj Hotel", "Deluxe",
                new BigDecimal("125.00"), 2, LocalDate.parse("2027-01-01"),
                LocalDate.parse("2027-01-04"), "attempt-1", null);
        when(bookings.beginCheckout("guest-1", "booking-1")).thenReturn(checkout);
        server.expect(requestTo("https://api.razorpay.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(requestTo("https://api.razorpay.com/v1/orders?receipt=attempt-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"items":[{"id":"order_existing","receipt":"attempt-1",
                          "amount":75000,"currency":"INR"}]}
                        """, MediaType.APPLICATION_JSON));
        RazorpayPaymentService service = new RazorpayPaymentService(
                builder.baseUrl("https://api.razorpay.com/v1").build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);

        RazorpayCheckoutOrderResponse response = service.createCheckout("guest-1", "booking-1");

        assertEquals("order_existing", response.orderId());
        verify(bookings).saveRazorpayOrder("booking-1", "attempt-1", "order_existing");
        server.verify();
    }

    @Test
    void verifiesRazorpaySignatureBeforeApplyingCapturedPayment() throws Exception {
        RoomBookingService bookings = mock(RoomBookingService.class);
        when(bookings.completeRazorpayPayment("booking-1", "order_test_1", "pay_test_1", 25000, "INR"))
                .thenReturn(false);
        RazorpayPaymentService service = new RazorpayPaymentService(
                RestClient.builder().build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);
        String payload = """
                {"event":"payment.captured","payload":{"payment":{"entity":{
                  "id":"pay_test_1","order_id":"order_test_1","amount":25000,"currency":"INR",
                  "notes":{"booking_id":"booking-1"}
                }}}}
                """;
        String signature = signature(WEBHOOK_SECRET, payload);

        service.handleWebhook(payload, signature);

        verify(bookings).completeRazorpayPayment("booking-1", "order_test_1", "pay_test_1", 25000, "INR");
    }

    @Test
    void rejectsWebhookWithInvalidSignature() {
        RoomBookingService bookings = mock(RoomBookingService.class);
        RazorpayPaymentService service = new RazorpayPaymentService(
                RestClient.builder().build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);

        assertThrows(ResponseStatusException.class,
                () -> service.handleWebhook("{}", "deadbeef"));
    }

    @Test
    void automaticallyRefundsCapturedPaymentForCancelledBooking() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RoomBookingService bookings = mock(RoomBookingService.class);
        when(bookings.completeRazorpayPayment("booking-1", "order_test_1", "pay_test_1", 25000, "INR"))
                .thenReturn(true);
        server.expect(requestTo("https://api.razorpay.com/v1/payments/pay_test_1/refund"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Refund-Idempotency", "booking-refund-booking-1"))
                .andRespond(withSuccess("{\"id\":\"rfnd_test_1\",\"status\":\"processed\"}",
                        MediaType.APPLICATION_JSON));
        RazorpayPaymentService service = new RazorpayPaymentService(
                builder.baseUrl("https://api.razorpay.com/v1").build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);
        String payload = """
                {"event":"payment.captured","payload":{"payment":{"entity":{
                  "id":"pay_test_1","order_id":"order_test_1","amount":25000,"currency":"INR",
                  "notes":{"booking_id":"booking-1"}
                }}}}
                """;

        service.handleWebhook(payload, signature(WEBHOOK_SECRET, payload));

        verify(bookings).completeRefundAndCancellation("booking-1", "rfnd_test_1", true);
        server.verify();
    }

    @Test
    void requestsFullRazorpayRefundWhenCancellingAPaidBooking() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RoomBookingService bookings = mock(RoomBookingService.class);
        when(bookings.beginCancellation("booking-1", "admin-1", true))
                .thenReturn(new CancellationDetails("booking-1", "pay_test_1", true, null, null));
        server.expect(requestTo("https://api.razorpay.com/v1/payments/pay_test_1/refund"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic a2V5X2lkOmtleV9zZWNyZXQ="))
                .andExpect(header("X-Refund-Idempotency", "booking-refund-booking-1"))
                .andExpect(content().json("{\"notes\":{\"booking_id\":\"booking-1\"}}"))
                .andRespond(withSuccess("{\"id\":\"rfnd_test_1\",\"status\":\"processed\"}",
                        MediaType.APPLICATION_JSON));
        RazorpayPaymentService service = new RazorpayPaymentService(
                builder.baseUrl("https://api.razorpay.com/v1").build(), bookings,
                new ObjectMapper(), true, "key_id", "key_secret", WEBHOOK_SECRET);

        service.cancelBooking("booking-1", "admin-1", true);

        verify(bookings).completeRefundAndCancellation("booking-1", "rfnd_test_1", true);
        server.verify();
    }

    private static String signature(String secret, String content) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
    }
}
