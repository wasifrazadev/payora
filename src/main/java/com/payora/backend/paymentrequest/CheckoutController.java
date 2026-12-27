package com.payora.backend.paymentrequest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.paymentrequest.dto.CheckoutDto;
import com.payora.backend.paymentrequest.dto.PayRequest;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.security.jwt.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {

    private final PaymentRequestService payments;
    private final CheckoutService checkout;

    public CheckoutController(PaymentRequestService payments, CheckoutService checkout) {
        this.payments = payments;
        this.checkout = checkout;
    }

    @GetMapping("/{reference}")
    public JsonResponse<CheckoutDto> view(@PathVariable("reference") String reference) {
        return JsonResponse.success(payments.getForCheckout(reference));
    }

    @PostMapping("/{reference}/pay")
    public JsonResponse<PaymentReceiptDto> pay(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable("reference") String reference,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PayRequest dto) {
        return JsonResponse.success("Payment successful",
                checkout.pay(principal.id(), reference, dto.pin(), idempotencyKey));
    }
}