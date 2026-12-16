package com.payora.backend.pin;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface PinRepository extends JpaRepository<UserPin, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from UserPin p where p.userId = :userId")
    Optional<UserPin> findByUserIdForUpdate(@Param("userId") Integer userId);
}