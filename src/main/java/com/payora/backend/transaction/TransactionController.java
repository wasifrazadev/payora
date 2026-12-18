package com.payora.backend.transaction;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.common.PageResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.transaction.dto.TransactionItemDto;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionQueryService queryService;

    public TransactionController(TransactionQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public JsonResponse<PageResponse<TransactionItemDto>> list(
            @AuthenticationPrincipal AuthenticatedUser usr,
            @RequestParam(value = "type", required = false) TransactionType type,
            @RequestParam(value = "status", required = false) TransactionStatus status,
            @RequestParam(value = "direction", required = false) FlowDirection direction,
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        TransactionFilter filter = new TransactionFilter(type, status, direction, from, to);
        return JsonResponse.success(queryService.history(usr.id(), filter, page, size));
    }

    @GetMapping("/{reference}")
    public JsonResponse<TransactionItemDto> detail(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable String reference
    ) {
        return JsonResponse.success(queryService.detail(usr.id(), reference));
    }
}