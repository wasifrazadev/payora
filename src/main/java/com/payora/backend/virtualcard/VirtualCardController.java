package com.payora.backend.virtualcard;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.virtualcard.dto.CardPaymentDto;
import com.payora.backend.virtualcard.dto.CardPinRequest;
import com.payora.backend.virtualcard.dto.IssueVirtualCardRequest;
import com.payora.backend.virtualcard.dto.RevealedCardDto;
import com.payora.backend.virtualcard.dto.UpdateLimitsRequest;
import com.payora.backend.virtualcard.dto.VirtualCardDto;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/virtual-cards")
public class VirtualCardController {

    private final VirtualCardService service;

    public VirtualCardController(VirtualCardService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<VirtualCardDto> issue(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody IssueVirtualCardRequest dto
    ) {
        return JsonResponse.success("Card created", service.issue(usr.id(), dto));
    }

    @GetMapping
    public JsonResponse<List<VirtualCardDto>> list(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(service.list(usr.id()));
    }

    @GetMapping("/{reference}")
    public JsonResponse<VirtualCardDto> get(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference
    ) {
        return JsonResponse.success(service.get(usr.id(), reference));
    }

    @PostMapping("/{reference}/reveal")
    public JsonResponse<RevealedCardDto> reveal(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference,
        @Valid @RequestBody CardPinRequest dto,
        HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store"); // the body holds the card number and CVV
        return JsonResponse.success(service.reveal(usr.id(), reference, dto.pin()));
    }

    @PostMapping("/{reference}/freeze")
    public JsonResponse<VirtualCardDto> freeze(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference
    ) {
        return JsonResponse.success("Card frozen", service.freeze(usr.id(), reference));
    }

    @PostMapping("/{reference}/unfreeze")
    public JsonResponse<VirtualCardDto> unfreeze(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference,
        @Valid @RequestBody CardPinRequest dto
    ) {
        return JsonResponse.success("Card unfrozen", service.unfreeze(usr.id(), reference, dto.pin()));
    }

    @PutMapping("/{reference}/limits")
    public JsonResponse<VirtualCardDto> updateLimits(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference,
        @Valid @RequestBody UpdateLimitsRequest dto
    ) {
        return JsonResponse.success("Limits updated", service.updateLimits(usr.id(), reference, dto));
    }

    @PostMapping("/{reference}/cancel")
    public JsonResponse<VirtualCardDto> cancel(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference,
        @Valid @RequestBody CardPinRequest dto
    ) {
        return JsonResponse.success("Card cancelled", service.cancel(usr.id(), reference, dto.pin()));
    }

    @GetMapping("/{reference}/payments")
    public JsonResponse<PageResponse<CardPaymentDto>> payments(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return JsonResponse.success(service.payments(usr.id(), reference, page, size));
    }
}