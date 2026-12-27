package com.payora.backend.merchant;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.InputNormalizer;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.dto.MerchantResponseDto;
import com.payora.backend.merchant.dto.RegisterMerchantRequest;
import com.payora.backend.merchant.dto.UpdateMerchantRequest;
import com.payora.backend.wallet.Wallet;
import com.payora.backend.wallet.WalletService;
import com.payora.backend.wallet.dto.WalletResponseDto;

@Service
public class MerchantService {

    private static final String RESERVED_NAME_PART = "payora";

    private final MerchantRepository repository;
    private final WalletService walletService;
    private final MerchantProperties props;

    public MerchantService(MerchantRepository repository, WalletService walletService, MerchantProperties props) {
        this.repository = repository;
        this.walletService = walletService;
        this.props = props;
    }

    // ------------------------------------------------------------
    // Merchant owner functions
    // ------------------------------------------------------------

    @Transactional
    public MerchantResponseDto register(Integer ownerId, RegisterMerchantRequest dto) {
        String name = dto.businessName().trim().replaceAll("\\s+", " ");

        if (name.toLowerCase(Locale.ROOT).contains(RESERVED_NAME_PART)) {
            throw new AppException(ErrorCode.BUSINESS_NAME_TAKEN);
        }
        if (repository.existsByOwnerId(ownerId)) {
            throw new AppException(ErrorCode.MERCHANT_ALREADY_EXISTS);
        }
        if (repository.existsByBusinessNameIgnoreCase(name)) {
            throw new AppException(ErrorCode.BUSINESS_NAME_TAKEN);
        }

        Merchant merchant = repository.save(Merchant.apply(
                ownerId, name, InputNormalizer.email(dto.supportEmail()),
                blankToNull(dto.websiteUrl()), blankToNull(dto.description())));

        Wallet wallet = walletService.createMerchantWallet(merchant.getId());
        autoApproveIfEnabled(merchant);

        return toDto(merchant, WalletResponseDto.from(wallet));
    }

    @Transactional(readOnly = true)
    public MerchantResponseDto getMine(Integer ownerId) {
        Merchant merchant = findByOwner(ownerId);
        return toDto(merchant, walletService.getMerchantWallet(merchant.getId()));
    }

    @Transactional
    public MerchantResponseDto updateProfile(Integer ownerId, UpdateMerchantRequest dto) {
        Merchant merchant = findByOwner(ownerId);
        merchant.updateProfile(InputNormalizer.email(dto.supportEmail()),
                blankToNull(dto.websiteUrl()), blankToNull(dto.description()));

        if (merchant.getStatus() == MerchantStatus.REJECTED) {
            merchant.resubmit();
        }
        autoApproveIfEnabled(merchant);

        return toDto(merchant, walletService.getMerchantWallet(merchant.getId()));
    }


    // ------------------------------------------------------------
    // For other modules
    // ------------------------------------------------------------

    @Transactional(readOnly = true)
    public Long requireActiveMerchantId(Integer ownerId) {
        Merchant merchant = findByOwner(ownerId);
        if (!merchant.isActive()) {
            throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, inactiveMessage(merchant));
        }
        return merchant.getId();
    }

    @Transactional(readOnly = true)
    public Map<Long, String> findNamesByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(ids).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getBusinessName));
    }

    /** Merchant id of the owner, whatever the merchant status is (used for read and revoke actions). */
    @Transactional(readOnly = true)
    public Long getMerchantId(Integer ownerId) {
        return findByOwner(ownerId).getId();
    }

    /** Throws unless the merchant exists and is ACTIVE. Used on every merchant API request. */
    @Transactional(readOnly = true)
    public void requireActive(Long merchantId) {
        Merchant merchant = findById(merchantId);
        if (!merchant.isActive()) {
            throw new AppException(ErrorCode.MERCHANT_NOT_ACTIVE, inactiveMessage(merchant));
        }
    }

    @Transactional(readOnly = true)
    public MerchantResponseDto getById(Long merchantId) {
        return toDto(findById(merchantId), walletService.getMerchantWallet(merchantId));
    }

    // ------------------------------------------------------------
    // Admin functions
    // ------------------------------------------------------------

    @Transactional
    public void approve(Long merchantId) {
        findById(merchantId).approve();
    }

    @Transactional
    public void reject(Long merchantId, String reason) {
        findById(merchantId).reject(reason);
    }

    @Transactional
    public void suspend(Long merchantId, String reason) {
        findById(merchantId).suspend(reason);
    }

    @Transactional
    public void reactivate(Long merchantId) {
        findById(merchantId).reactivate();
    }

    @Transactional(readOnly = true)
    public boolean isActive(Long merchantId) {
        return findById(merchantId).isActive();
    }

    @Transactional(readOnly = true)
    public Integer getOwnerId(Long merchantId) {
        return findById(merchantId).getOwnerId();
    }

    // ------------------------------------------------------------
    // Helper functions
    // ------------------------------------------------------------

    private void autoApproveIfEnabled(Merchant merchant) {
        if (props.autoApprove() && merchant.getStatus() == MerchantStatus.PENDING) {
            merchant.approve();
        }
    }

    private Merchant findByOwner(Integer ownerId) {
        return repository.findByOwnerId(ownerId)
                .orElseThrow(() -> new AppException(ErrorCode.MERCHANT_NOT_FOUND));
    }

    private Merchant findById(Long merchantId) {
        return repository.findById(merchantId)
                .orElseThrow(() -> new AppException(ErrorCode.MERCHANT_NOT_FOUND, "Merchant not found"));
    }

    private String inactiveMessage(Merchant merchant) {
        return switch (merchant.getStatus()) {
            case PENDING -> "Your merchant account is waiting for approval";
            case SUSPENDED -> "Your merchant account is suspended";
            case REJECTED -> "Your merchant application was rejected";
            default -> "Your merchant account is not active";
        };
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private MerchantResponseDto toDto(Merchant m, WalletResponseDto wallet) {
        return new MerchantResponseDto(m.getBusinessName(), m.getSupportEmail(), m.getWebsiteUrl(),
                m.getDescription(), m.getStatus(), m.getStatusReason(), m.getApprovedAt(), m.getCreatedAt(), wallet);
    }
}