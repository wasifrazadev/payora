package com.payora.backend.linkedcard;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.linkedcard.dto.AddCardRequest;
import com.payora.backend.linkedcard.dto.CardResponseDto;
import com.payora.backend.linkedcard.gateway.CardDetails;
import com.payora.backend.linkedcard.gateway.CardGateway;

@Service
public class CardService {

    private final CardRepository repository;
    private final CardGateway gateway;
    private final CardProperties props;

    public CardService(CardRepository repository, CardGateway gateway, CardProperties props) {
        this.repository = repository;
        this.gateway = gateway;
        this.props = props;
    }

    public CardResponseDto addCard(Integer userId, AddCardRequest dto) {
        String number = dto.cardNumber().replaceAll("[ -]", "");

        if (!number.matches("\\d{16}")) {
            throw new AppException(ErrorCode.INVALID_CARD, "Card number must be 16 digits");
        }

        CardBrand brand = CardRules.detectBrand(number)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CARD, "Only Visa and Mastercard are supported"));
        
        if (!CardRules.passesLuhn(number)) {
            throw new AppException(ErrorCode.INVALID_CARD, "Card number is invalid");
        }

        YearMonth expiry = YearMonth.of(dto.expiryYear(), dto.expiryMonth());
        YearMonth now = YearMonth.now(ZoneOffset.UTC);

        if (expiry.isBefore(now)) {
            throw new AppException(ErrorCode.CARD_EXPIRED);
        }

        if (expiry.isAfter(now.plusYears(20))) {
            throw new AppException(ErrorCode.INVALID_CARD, "Expiry date is invalid");
        }

        if (repository.countByUserIdAndStatus(userId, CardStatus.ACTIVE) >= props.maxCardsPerUser()) {
            throw new AppException(ErrorCode.CARD_LIMIT_REACHED,
                    "You can link at most " + props.maxCardsPerUser() + " cards. Remove one to add another");
        }

        String token = gateway.tokenize(new CardDetails(
                number, dto.expiryMonth(), dto.expiryYear(), dto.cvv(), dto.holderName()));

        LinkedCard card = LinkedCard.create(userId, brand, number.substring(12),
                dto.expiryMonth(), dto.expiryYear(), dto.holderName().trim(), token);

        return CardResponseDto.from(repository.save(card));
    }

    @Transactional(readOnly = true)
    public List<CardResponseDto> listCards(Integer userId) {
        return repository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, CardStatus.ACTIVE)
                .stream().map(CardResponseDto::from).toList();
    }

    public void removeCard(Integer userId, Long cardId) {
        LinkedCard card = repository.findByIdAndUserIdAndStatus(cardId, userId, CardStatus.ACTIVE)
                .orElseThrow(() -> new AppException(ErrorCode.CARD_NOT_FOUND));
                
        card.remove();
        repository.save(card);
    }

    @Transactional(readOnly = true)
    public LinkedCard getChargeableCard(Integer userId, Long cardId) {
        LinkedCard card = repository.findByIdAndUserIdAndStatus(cardId, userId, CardStatus.ACTIVE)
                .orElseThrow(() -> new AppException(ErrorCode.CARD_NOT_FOUND));
        if (card.isExpired()) {
            throw new AppException(ErrorCode.CARD_EXPIRED);
        }
        return card;
    }

    @Transactional(readOnly = true)
    public Map<Long, CardSummary> findSummariesByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        // Removed cards also appear
        return repository.findAllById(ids).stream()
                .collect(Collectors.toMap(LinkedCard::getId, c -> new CardSummary(c.getBrand(), c.getLast4())));
    }
}