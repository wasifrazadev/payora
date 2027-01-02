package com.payora.backend.stats;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.payora.backend.common.JsonResponse;
import com.payora.backend.security.jwt.AuthenticatedUser;
import com.payora.backend.stats.dto.MerchantStatsDto;
import com.payora.backend.stats.dto.RevenueByMonthDto;

@RestController
@RequestMapping("/api/v1/merchants/me/stats")
public class MerchantStatsController {

    private final StatsService stats;

    public MerchantStatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping
    public JsonResponse<MerchantStatsDto> summary(@AuthenticationPrincipal AuthenticatedUser usr) {
        return JsonResponse.success(stats.merchantStats(usr.id()));
    }

    @GetMapping("/revenue-by-month")
    public JsonResponse<RevenueByMonthDto> revenueByMonth(
        @AuthenticationPrincipal AuthenticatedUser usr,
        @RequestParam(required = false) Integer year
    ) {
        return JsonResponse.success(stats.revenueByMonth(usr.id(), year));
    }
}