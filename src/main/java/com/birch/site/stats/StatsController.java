package com.birch.site.stats;

import com.birch.site.contribution.ContributionRepository;
import com.birch.site.contribution.ContributionType;
import com.birch.site.loan.LoanRepository;
import com.birch.site.loan.LoanStatus;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Stats", description = "SACCO finance totals for signed-in users. No personal data.")
public class StatsController {

    private final UserRepository users;
    private final ContributionRepository contributions;
    private final LoanRepository loans;

    @Operation(summary = "Finance dashboard", description = "Totals and the last 6 months of contributions.")
    @GetMapping("/stats")
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> stats() {
        List<String> periods = new ArrayList<>();
        YearMonth now = YearMonth.now();
        for (int i = 5; i >= 0; i--) periods.add(now.minusMonths(i).toString());

        Map<String, Map<String, BigDecimal>> byPeriod = new HashMap<>();
        for (Object[] r : contributions.totalsByPeriodAndType(periods)) {
            byPeriod.computeIfAbsent((String) r[0], k -> new HashMap<>())
                    .put(((ContributionType) r[1]).name().toLowerCase(), new BigDecimal(r[2].toString()));
        }
        List<Map<String, Object>> byMonth = periods.stream().map(p -> {
            Map<String, BigDecimal> t = byPeriod.getOrDefault(p, Map.of());
            return Map.<String, Object>of("period", p,
                    "monthly", t.getOrDefault("monthly", BigDecimal.ZERO),
                    "voluntary", t.getOrDefault("voluntary", BigDecimal.ZERO));
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("members", users.findAll().stream().filter(u -> u.getUsrStatus() == UserStatus.ACTIVE).count());
        out.put("totalContributions", contributions.total());
        out.put("monthlyContributions", contributions.totalByType(ContributionType.MONTHLY));
        out.put("voluntaryContributions", contributions.totalByType(ContributionType.VOLUNTARY));
        out.put("loansDisbursed", Map.of("count", loans.countByStatus(LoanStatus.APPROVED), "amount", loans.sumAmountByStatus(LoanStatus.APPROVED)));
        out.put("applicationsInProgress", loans.countByStatusIn(EnumSet.of(LoanStatus.PENDING, LoanStatus.REVIEW)));
        out.put("byMonth", byMonth);
        return ResponseEntity.ok(ApiResponseWrapper.success(out));
    }
}
