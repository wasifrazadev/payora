package com.payora.backend.virtualcard;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface VirtualCardRepository extends JpaRepository<VirtualCard, Long> {

    Optional<VirtualCard> findByReferenceAndUserId(String reference, Integer userId);

    List<VirtualCard> findByUserIdAndStatusNotOrderByIdDesc(Integer userId, VirtualCardStatus status);

    long countByUserIdAndStatusNot(Integer userId, VirtualCardStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from VirtualCard c where c.reference = :reference and c.userId = :userId")
    Optional<VirtualCard> findForUpdate(@Param("reference") String reference, @Param("userId") Integer userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from VirtualCard c where c.numberHash = :hash")
    Optional<VirtualCard> findByNumberHashForUpdate(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from VirtualCard c where c.id = :id")
    Optional<VirtualCard> findByIdForUpdate(@Param("id") Long id);
}