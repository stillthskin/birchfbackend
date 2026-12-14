package com.birch.site.contribution;

import com.birch.site.user.User;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "Contributions", description = "The signed-in member's savings")
public class ContributionController {

    private final ContributionRepository repo;

    @Operation(summary = "My contributions", description = "The caller's contributions, newest first.")
    @GetMapping("/contributions")
    public ResponseEntity<ApiResponseWrapper<List<Map<String, Object>>>> mine(@AuthenticationPrincipal User me) {
        return ResponseEntity.ok(ApiResponseWrapper.success(repo.findByUserIdOrderByDateDesc(me.getUsrId()).stream()
                .map(c -> Map.<String, Object>of(
                        "id", c.getId(),
                        "period", c.getPeriod(),
                        "date", c.getDate().toString(),
                        "type", c.getType().name().toLowerCase(),
                        "amount", c.getAmount() == null ? BigDecimal.ZERO : c.getAmount(),
                        "method", c.getMethod() == null ? "" : c.getMethod(),
                        "ref", c.getRef() == null ? "" : c.getRef()))
                .toList()));
    }
}
