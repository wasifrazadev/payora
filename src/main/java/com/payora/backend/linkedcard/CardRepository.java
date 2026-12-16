package com.payora.backend.linkedcard;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CardRepository extends JpaRepository<LinkedCard, Long> {

    List<LinkedCard> findByUserIdAndStatusOrderByCreatedAtDesc(Integer userId, CardStatus status);

    Optional<LinkedCard> findByIdAndUserIdAndStatus(Long id, Integer userId, CardStatus status);

    long countByUserIdAndStatus(Integer userId, CardStatus status);
}