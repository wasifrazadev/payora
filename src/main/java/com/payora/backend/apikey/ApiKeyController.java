package com.payora.backend.apikey;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.apikey.dto.ApiKeyCreatedDto;
import com.payora.backend.apikey.dto.ApiKeyDto;
import com.payora.backend.apikey.dto.CreateApiKeyRequest;
import com.payora.backend.common.JsonResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/merchants/me/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<ApiKeyCreatedDto> create(
        @AuthenticationPrincipal AuthenticatedUser principal,
        @Valid @RequestBody CreateApiKeyRequest dto,
        HttpServletResponse response
    ) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store"); // the body contains a secret
        return JsonResponse.success("API key created. Copy it now, it will not be shown again",
                apiKeyService.create(principal.id(), dto));
    }

    @GetMapping
    public JsonResponse<List<ApiKeyDto>> list(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(apiKeyService.list(usr.id()));
    }

    @DeleteMapping("/{id}")
    public JsonResponse<Void> revoke(@AuthenticationPrincipal AuthenticatedUser usr, @PathVariable Long id) {
        apiKeyService.revoke(usr.id(), id);
        return JsonResponse.success("API key revoked", null);
    }
}