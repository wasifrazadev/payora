package com.payora.backend.transaction;

import java.time.Instant;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

final class TransactionSpecs {

    private TransactionSpecs() {
    }

    static Specification<Transaction> visibleTo(Integer userId) {
        return (root, query, cb) -> cb.or(
                // what I did myself, except merchant refunds
                cb.and(cb.equal(root.get("createdBy"), userId),
                        cb.notEqual(root.get("type"), TransactionType.REFUND)),
                // what others did to me (transfers and refunds I received), once completed
                cb.and(cb.equal(root.get("receiverId"), userId),
                        cb.equal(root.get("status"), TransactionStatus.COMPLETED)));
    }

    static Specification<Transaction> hasType(TransactionType type) {
        return (root, query, cb) -> cb.equal(root.get("type"), type);
    }

    static Specification<Transaction> hasStatus(TransactionStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    static Specification<Transaction> hasReference(String reference) {
        return (root, query, cb) -> cb.equal(root.get("reference"), reference);
    }

    static Specification<Transaction> createdFrom(Instant from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from);
    }

    static Specification<Transaction> createdBefore(Instant before) {
        return (root, query, cb) -> cb.lessThan(root.<Instant>get("createdAt"), before);
    }

    static Specification<Transaction> flow(Integer userId, FlowDirection direction) {
        return (root, query, cb) -> {
            Predicate mine = cb.equal(root.get("createdBy"), userId);
            Predicate toMe = cb.equal(root.get("receiverId"), userId);
            Predicate topUp = cb.equal(root.get("type"), TransactionType.TOPUP);
            Predicate withdrawal = cb.equal(root.get("type"), TransactionType.WITHDRAWAL);
            Predicate transfer = cb.equal(root.get("type"), TransactionType.TRANSFER);
            Predicate merchantDeposit = cb.equal(root.get("type"), TransactionType.MERCHANT_DEPOSIT);
            Predicate merchantWithdrawal = cb.equal(root.get("type"), TransactionType.MERCHANT_WITHDRAWAL);
            Predicate payment = cb.equal(root.get("type"), TransactionType.PAYMENT);
            Predicate refund = cb.equal(root.get("type"), TransactionType.REFUND);

            return direction == FlowDirection.IN
                    ? cb.or(cb.and(topUp, mine), cb.and(transfer, toMe), cb.and(merchantWithdrawal, mine),
                            cb.and(refund, toMe))
                    : cb.or(cb.and(withdrawal, mine), cb.and(transfer, mine), cb.and(merchantDeposit, mine),
                            cb.and(payment, mine));
        };
    }
}