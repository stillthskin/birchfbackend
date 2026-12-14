package com.birch.site.member;

import com.birch.site.contribution.ContributionRepository;
import com.birch.site.loan.LoanService;
import com.birch.site.user.MemberNumber;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "Members", description = "Guarantor picker")
public class MemberController {

    private final UserRepository users;
    private final ContributionRepository contributions;
    private final LoanService loanService;

    @Operation(summary = "Members who can guarantee", description = "All active users except the caller: { id, memberNo, name, savings, guaranteed }.")
    @GetMapping("/members")
    public ResponseEntity<ApiResponseWrapper<List<Map<String, Object>>>> members(@AuthenticationPrincipal User me) {
        Map<Long, BigDecimal> savings = contributions.savingsByUser().stream()
                .collect(java.util.stream.Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> new BigDecimal(r[1].toString())));
        Map<Long, BigDecimal> guaranteed = loanService.guaranteedByUser();
        return ResponseEntity.ok(ApiResponseWrapper.success(users.findAll().stream()
                .filter(u -> u.getUsrStatus() == UserStatus.ACTIVE && !u.getUsrId().equals(me.getUsrId()))
                .sorted(Comparator.comparing(User::getFirstname, String.CASE_INSENSITIVE_ORDER))
                .map(u -> Map.<String, Object>of(
                        "id", u.getUsrId(),
                        "memberNo", MemberNumber.of(u),
                        "name", (u.getFirstname() + " " + u.getLastname()).trim(),
                        "savings", savings.getOrDefault(u.getUsrId(), BigDecimal.ZERO),
                        "guaranteed", guaranteed.getOrDefault(u.getUsrId(), BigDecimal.ZERO)))
                .toList()));
    }
}
