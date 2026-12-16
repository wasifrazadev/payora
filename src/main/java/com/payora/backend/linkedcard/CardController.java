package com.payora.backend.linkedcard;

import java.util.List;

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

import com.payora.backend.common.JsonResponse;
import com.payora.backend.linkedcard.dto.AddCardRequest;
import com.payora.backend.linkedcard.dto.CardResponseDto;
import com.payora.backend.security.jwt.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/cards")
public class CardController {

    private final CardService cardService;

    public CardController(CardService cardService) {
        this.cardService = cardService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JsonResponse<CardResponseDto> add(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @Valid @RequestBody AddCardRequest dto
    ) {
        return JsonResponse.success("Card linked successfully", cardService.addCard(usr.id(), dto));
    }

    @GetMapping
    public JsonResponse<List<CardResponseDto>> list(@AuthenticationPrincipal AuthenticatedUser principal) {
        return JsonResponse.success(cardService.listCards(principal.id()));
    }

    @DeleteMapping("/{id}")
    public JsonResponse<Void> remove(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @PathVariable Long id
    ) {
        cardService.removeCard(usr.id(), id);
        return JsonResponse.success("Card removed", null);
    }
}