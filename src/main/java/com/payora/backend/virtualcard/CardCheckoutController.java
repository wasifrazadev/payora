package com.payora.backend.virtualcard;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.paymentrequest.dto.PaymentReceiptDto;
import com.payora.backend.virtualcard.dto.PayWithCardRequest;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Public: a customer pays a merchant's checkout with a Payora card, without logging in. */
@RestController
@RequestMapping("/api/v1/checkout")
public class CardCheckoutController {

    private final CardCheckoutService cardCheckout;

    public CardCheckoutController(CardCheckoutService cardCheckout) {
        this.cardCheckout = cardCheckout;
    }

    @PostMapping("/{reference}/pay-card")
    public JsonResponse<PaymentReceiptDto> payWithCard(
        @PathVariable String reference,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody PayWithCardRequest dto,
        HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return JsonResponse.success("Payment successful",
                cardCheckout.pay(reference, dto.toCredentials(), idempotencyKey));
    }
}