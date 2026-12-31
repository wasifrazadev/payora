package com.payora.backend.webhook;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.webhook.dto.ConfigureWebhookRequest;
import com.payora.backend.webhook.dto.PinConfirmation;
import com.payora.backend.webhook.dto.WebhookEndpointDto;
import com.payora.backend.webhook.dto.WebhookEventDto;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchants/me/webhook")
public class WebhookController {

    private final WebhookEndpointService endpointService;
    private final WebhookEventService eventService;

    public WebhookController(WebhookEndpointService endpointService, WebhookEventService eventService) {
        this.endpointService = endpointService;
        this.eventService = eventService;
    }

    @GetMapping
    public JsonResponse<WebhookEndpointDto> get(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(endpointService.get(usr.id()));
    }

    @PutMapping
    public JsonResponse<WebhookEndpointDto> configure
    (@AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody ConfigureWebhookRequest dto,
        HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store"); // the body can contain a secret
        WebhookEndpointDto result = endpointService.configure(usr.id(), dto);
        return JsonResponse.success(result.signingSecret() != null
                ? "Webhook created. Copy the signing secret now, it will not be shown again"
                : "Webhook updated", result);
    }

    @PostMapping("/rotate-secret")
    public JsonResponse<WebhookEndpointDto> rotateSecret(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody PinConfirmation dto,   
        HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return JsonResponse.success("New signing secret created. The old one no longer works",
                endpointService.rotateSecret(usr.id(), dto.pin()));
    }

    @DeleteMapping
    public JsonResponse<Void> remove(@AuthenticationPrincipal AuthenticatedUser usr) {
        endpointService.remove(usr.id());
        return JsonResponse.success("Webhook removed", null);
    }

    @PostMapping("/test")
    public JsonResponse<WebhookEventDto> test(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success("Test event queued", eventService.sendTest(usr.id()));
    }

    @GetMapping("/events")
    public JsonResponse<PageResponse<WebhookEventDto>> events(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestParam(required = false) WebhookEventStatus status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return JsonResponse.success(eventService.list(usr.id(), status, page, size));
    }

    @GetMapping("/events/{eventId}")
    public JsonResponse<WebhookEventDto> event(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String eventId
    ) {
        return JsonResponse.success(eventService.get(usr.id(), eventId));
    }

    @PostMapping("/events/{eventId}/resend")
    public JsonResponse<WebhookEventDto> resend(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String eventId
    ) {
        return JsonResponse.success("Event queued again", eventService.resend(usr.id(), eventId));
    }
}