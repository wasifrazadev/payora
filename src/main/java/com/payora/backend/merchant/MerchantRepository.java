package com.payora.backend.merchant;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRepository extends JpaRepository<Merchant, Long> {

    Optional<Merchant> findByOwnerId(Integer ownerId);

    boolean existsByOwnerId(Integer ownerId);

    boolean existsByBusinessNameIgnoreCase(String businessName);
}