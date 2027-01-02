package com.payora.backend.stats;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.merchant.MerchantService;
import com.payora.backend.stats.StatsRepository.MonthlyRefunds;
import com.payora.backend.stats.StatsRepository.MonthlySales;
import com.payora.backend.stats.StatsRepository.UserTotals;
import com.payora.backend.stats.StatsRepository.MerchantTotals;
import com.payora.backend.stats.dto.CountMetric;
import com.payora.backend.stats.dto.MerchantStatsDto;
import com.payora.backend.stats.dto.MoneyMetric;
import com.payora.backend.stats.dto.MonthlyRevenueDto;
import com.payora.backend.stats.dto.PeriodDto;
import com.payora.backend.stats.dto.RevenueByMonthDto;
import com.payora.backend.stats.dto.UserStatsDto;
import com.payora.backend.transaction.HistoryProperties;
import com.payora.backend.wallet.WalletProperties;

@Service
public class StatsService {

    private final StatsRepository repository;
    private final MerchantService merchantService;
    private final WalletProperties walletProps;
    private final ZoneId zone;

    public StatsService(StatsRepository repository, MerchantService merchantService,
                        WalletProperties walletProps, HistoryProperties historyProps) {
        this.repository = repository;
        this.merchantService = merchantService;
        this.walletProps = walletProps;
        this.zone = ZoneId.of(historyProps.zone());          // the same zone the history date filters use
    }

    @Transactional(readOnly = true)
    public UserStatsDto userStats(Integer userId, YearMonth requestedMonth) {
        YearMonth currentMonth = YearMonth.now(zone);
        YearMonth month = (requestedMonth == null) ? currentMonth : requestedMonth;
        if (month.isAfter(currentMonth)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "month cannot be in the future");
        }

        StatsPeriod period = StatsPeriod.of(month, zone);
        StatsPeriod previousPeriod = StatsPeriod.of(month.minusMonths(1), zone);
        UserTotals current = repository.userTotals(userId, period.start(), period.end());
        UserTotals previous = repository.userTotals(userId, previousPeriod.start(), previousPeriod.end());

        return new UserStatsDto(walletProps.currency(), zone.getId(),
                PeriodDto.of(period), PeriodDto.of(previousPeriod),
                MoneyMetric.of(current.income(), previous.income()),
                MoneyMetric.of(current.expense(), previous.expense()),
                CountMetric.of(current.completed(), previous.completed()),
                CountMetric.of(current.pending(), previous.pending()),
                current.income().subtract(current.expense()));
    }

    @Transactional(readOnly = true)
    public MerchantStatsDto merchantStats(Integer ownerId) {
        Long merchantId = merchantService.getMerchantId(ownerId);
        MerchantTotals totals = repository.merchantTotals(merchantId, Instant.now());

        BigDecimal netRevenue = totals.grossSales().subtract(totals.fees()).subtract(totals.refunded());
        BigDecimal successRate = Percent.share(totals.successful(), totals.successful() + totals.failed());

        return new MerchantStatsDto(walletProps.currency(), netRevenue, totals.grossSales(), totals.fees(),
                totals.refunded(), totals.successful(), totals.failed(), totals.open(), successRate);
    }

    @Transactional(readOnly = true)
    public RevenueByMonthDto revenueByMonth(Integer ownerId, Integer requestedYear) {
        int currentYear = Year.now(zone).getValue();
        int year = (requestedYear == null) ? currentYear : requestedYear;
        if (year < 2000 || year > currentYear) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "year must be between 2000 and " + currentYear);
        }
        Long merchantId = merchantService.getMerchantId(ownerId);

        Instant start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant();
        Instant end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant();

        Map<Integer, MonthlySales> sales = repository.salesByMonth(merchantId, start, end, zone.getId()).stream()
                .collect(Collectors.toMap(MonthlySales::month, Function.identity()));
        Map<Integer, BigDecimal> refunds = repository.refundsByMonth(merchantId, start, end, zone.getId()).stream()
                .collect(Collectors.toMap(MonthlyRefunds::month, MonthlyRefunds::amount));

        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        BigDecimal total = zero;
        List<MonthlyRevenueDto> months = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            MonthlySales monthSales = sales.get(month);
            BigDecimal net = (monthSales == null) ? zero : monthSales.net();
            BigDecimal gross = (monthSales == null) ? zero : monthSales.gross();
            long payments = (monthSales == null) ? 0 : monthSales.payments();
            BigDecimal refunded = refunds.getOrDefault(month, zero);

            BigDecimal revenue = net.subtract(refunded);
            total = total.add(revenue);
            months.add(new MonthlyRevenueDto(month, revenue, gross, refunded, payments));
        }
        return new RevenueByMonthDto(year, walletProps.currency(), zone.getId(), total, months);
    }
}