package com.wasim.hotel.controllers;

import com.wasim.hotel.payload.RazorpayPaymentConfigResponse;
import com.wasim.hotel.services.RazorpayPaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hotels/payments/razorpay")
public class RazorpayWebhookController {

    private final RazorpayPaymentService razorpayPaymentService;

    public RazorpayWebhookController(RazorpayPaymentService razorpayPaymentService) {
        this.razorpayPaymentService = razorpayPaymentService;
    }

    @GetMapping("/config")
    public RazorpayPaymentConfigResponse config() {
        return new RazorpayPaymentConfigResponse(razorpayPaymentService.isEnabled());
    }

    @PostMapping("/webhook")
    @ResponseStatus(HttpStatus.OK)
    public void receive(
            @RequestBody String payload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        razorpayPaymentService.handleWebhook(payload, signature);
    }
}
