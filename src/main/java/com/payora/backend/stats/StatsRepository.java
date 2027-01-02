package com.payora.backend.stats;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Repository
public class StatsRepository {

    public record UserTotals(BigDecimal income, BigDecimal expense, long completed, long pending) {}

    public record MerchantTotals(BigDecimal grossSales, BigDecimal fees, BigDecimal refunded,
                                 long successful, long failed, long open) {}

    public record MonthlySales(int month, BigDecimal net, BigDecimal gross, long payments) {}

    public record MonthlyRefunds(int month, BigDecimal amount) {}

    // Same rules as the transactions a user sees in the history: what the user did (without merchant refunds),
    // plus the completed transfers and refunds the user received.
    private static final String USER_TOTALS = """
            SELECT
                COALESCE(SUM(CASE WHEN x.flow = 'IN'  AND x.status = 'COMPLETED' THEN x.amount END), 0),
                COALESCE(SUM(CASE WHEN x.flow = 'OUT' AND x.status = 'COMPLETED' THEN x.amount END), 0),
                COUNT(*) FILTER (WHERE x.status = 'COMPLETED'),
                COUNT(*) FILTER (WHERE x.status = 'PENDING')
            FROM (
                SELECT t.amount, t.status,
                       CASE
                           WHEN t.created_by = :userId AND t.type IN ('TOPUP', 'MERCHANT_WITHDRAWAL') THEN 'IN'
                           WHEN t.created_by = :userId THEN 'OUT'
                           ELSE 'IN'
                       END AS flow
                FROM transactions t
                WHERE t.created_at >= :start AND t.created_at < :end
                  AND (
                        (t.created_by = :userId
                            AND t.type IN ('TOPUP', 'MERCHANT_WITHDRAWAL', 'WITHDRAWAL', 'MERCHANT_DEPOSIT', 'TRANSFER', 'PAYMENT'))
                     OR (t.receiver_id = :userId AND t.type IN ('TRANSFER', 'REFUND') AND t.status = 'COMPLETED')
                      )
            ) x
            """;

    private static final String MERCHANT_TOTALS = """
            SELECT
                COALESCE(SUM(CASE WHEN p.status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') THEN p.amount END), 0),
                COALESCE(SUM(CASE WHEN p.status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') THEN p.fee_amount END), 0),
                COALESCE(SUM(CASE WHEN p.status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED') THEN p.refunded_amount END), 0),
                COUNT(*) FILTER (WHERE p.status IN ('PAID', 'PARTIALLY_REFUNDED', 'REFUNDED')),
                COUNT(*) FILTER (WHERE p.status IN ('CANCELLED', 'EXPIRED')
                                    OR (p.status = 'CREATED' AND p.expires_at <= :now)),
                COUNT(*) FILTER (WHERE p.status = 'CREATED' AND p.expires_at > :now)
            FROM payment_requests p
            WHERE p.merchant_id = :merchantId
            """;

    private static final String SALES_BY_MONTH = """
            SELECT CAST(EXTRACT(MONTH FROM (p.paid_at AT TIME ZONE :zone)) AS INTEGER),
                   SUM(p.net_amount), SUM(p.amount), COUNT(*)
            FROM payment_requests p
            WHERE p.merchant_id = :merchantId AND p.paid_at >= :start AND p.paid_at < :end
            GROUP BY 1
            """;

    private static final String REFUNDS_BY_MONTH = """
            SELECT CAST(EXTRACT(MONTH FROM (r.created_at AT TIME ZONE :zone)) AS INTEGER), SUM(r.amount)
            FROM refunds r
            WHERE r.merchant_id = :merchantId AND r.created_at >= :start AND r.created_at < :end
            GROUP BY 1
            """;

    @PersistenceContext
    private EntityManager entityManager;

    public UserTotals userTotals(Integer userId, Instant start, Instant end) {
        Object[] row = (Object[]) entityManager.createNativeQuery(USER_TOTALS)
                .setParameter("userId", userId)
                .setParameter("start", start)
                .setParameter("end", end)
                .getSingleResult();
        return new UserTotals(money(row[0]), money(row[1]), count(row[2]), count(row[3]));
    }

    public MerchantTotals merchantTotals(Long merchantId, Instant now) {
        Object[] row = (Object[]) entityManager.createNativeQuery(MERCHANT_TOTALS)
                .setParameter("merchantId", merchantId)
                .setParameter("now", now)
                .getSingleResult();
        return new MerchantTotals(money(row[0]), money(row[1]), money(row[2]),
                count(row[3]), count(row[4]), count(row[5]));
    }

    @SuppressWarnings("unchecked")
    public List<MonthlySales> salesByMonth(Long merchantId, Instant start, Instant end, String zone) {
        List<Object[]> rows = entityManager.createNativeQuery(SALES_BY_MONTH)
                .setParameter("merchantId", merchantId)
                .setParameter("start", start)
                .setParameter("end", end)
                .setParameter("zone", zone)
                .getResultList();
        return rows.stream()
                .map(row -> new MonthlySales(((Number) row[0]).intValue(), money(row[1]), money(row[2]), count(row[3])))
                .toList();
    }

    @SuppressWarnings("unchecked")
    public List<MonthlyRefunds> refundsByMonth(Long merchantId, Instant start, Instant end, String zone) {
        List<Object[]> rows = entityManager.createNativeQuery(REFUNDS_BY_MONTH)
                .setParameter("merchantId", merchantId)
                .setParameter("start", start)
                .setParameter("end", end)
                .setParameter("zone", zone)
                .getResultList();
        return rows.stream()
                .map(row -> new MonthlyRefunds(((Number) row[0]).intValue(), money(row[1])))
                .toList();
    }

    /** The database returns NUMERIC(19,2) sums. Two decimals always, so the JSON strings look like 1000.00 */
    private static BigDecimal money(Object value) {
        BigDecimal amount = (value instanceof BigDecimal decimal) ? decimal : new BigDecimal(String.valueOf(value));
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static long count(Object value) {
        return ((Number) value).longValue();
    }
}