package com.birch.site.contribution;

import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Admins record contributions by hand, e.g. from the Bank of Africa statement for payments made
 * to the paybill, or for cash. The payment reference (M-Pesa code or bank ref) must be unique,
 * so the same payment cannot be recorded twice.
 */
@RestController
@RequestMapping("/admin/contributions")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin contributions", description = "Record and list contributions. ADMIN and SUPER_ADMIN only.")
public class AdminContributionController {

    private static final Set<String> METHODS = Set.of("M-Pesa Paybill", "Bank deposit", "Bank transfer", "Cash", "Cheque");

    private final ContributionRepository repo;
    private final UserRepository users;

    public record RecordRequest(Long userId, String type, BigDecimal amount, String date, String period, String method, String ref) {}

    @Operation(summary = "Recently recorded contributions", description = "The latest 50, any member.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<List<Map<String, Object>>>> recent() {
        List<Contribution> list = repo.findTop50ByOrderByIdDesc();
        Set<BigDecimal> ids = new HashSet<>();
        list.forEach(c -> { ids.add(BigDecimal.valueOf(c.getUserId())); if (c.getRecordedBy() != null) ids.add(BigDecimal.valueOf(c.getRecordedBy())); });
        Map<Long, String> names = users.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getUsrId, u -> (u.getFirstname() + " " + u.getLastname()).trim()));
        return ResponseEntity.ok(ApiResponseWrapper.success(list.stream().map(c -> toMap(c, names::get)).toList()));
    }

    @Operation(summary = "Record a contribution",
            description = "Body: { userId, type: monthly|voluntary, amount, date (yyyy-MM-dd, default today), period (yyyy-MM, default the date's month), method, ref }. ref is the M-Pesa or bank reference and must be unique.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping
    @Transactional
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> record(@RequestBody RecordRequest req, @AuthenticationPrincipal User me) {
        if (req.userId() == null) throw new IllegalArgumentException("Choose the member who paid.");
        User member = users.findById(BigDecimal.valueOf(req.userId())).orElseThrow(() -> new IllegalArgumentException("Member not found."));
        if (member.getUsrId().equals(me.getUsrId())) throw new IllegalArgumentException("You cannot record your own payment. Ask another administrator.");
        if (member.getUsrStatus() != UserStatus.ACTIVE) throw new IllegalArgumentException("That member's account is not active.");

        ContributionType type;
        try { type = ContributionType.valueOf(String.valueOf(req.type()).trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Type must be monthly or voluntary."); }

        if (req.amount() == null || req.amount().signum() <= 0) throw new IllegalArgumentException("Enter an amount greater than 0.");
        if (req.amount().scale() > 2) throw new IllegalArgumentException("Amounts can have at most 2 decimal places.");

        LocalDate date;
        try { date = isBlank(req.date()) ? LocalDate.now() : LocalDate.parse(req.date().trim()); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("Dates must look like 2026-12-31."); }
        if (date.isAfter(LocalDate.now())) throw new IllegalArgumentException("The payment date cannot be in the future.");

        String period;
        try { period = isBlank(req.period()) ? YearMonth.from(date).toString() : YearMonth.parse(req.period().trim()).toString(); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("The month must look like 2026-12."); }

        String method = isBlank(req.method()) ? "M-Pesa Paybill" : req.method().trim();
        if (!METHODS.contains(method)) throw new IllegalArgumentException("Method must be one of: " + String.join(", ", METHODS));

        if (isBlank(req.ref())) throw new IllegalArgumentException("Enter the payment reference (M-Pesa code or bank reference).");
        String ref = req.ref().trim().toUpperCase();
        if (ref.length() > 40) throw new IllegalArgumentException("The reference is too long.");
        if (repo.referenceUsed(ref)) throw new IllegalArgumentException("A payment with reference " + ref + " is already recorded.");

        if (type == ContributionType.MONTHLY && repo.existsByUserIdAndPeriodAndType(member.getUsrId(), period, type)) {
            throw new IllegalArgumentException(member.getFirstname() + " has already paid the monthly contribution for " + period + ". Record it as voluntary instead.");
        }

        Contribution c = repo.save(Contribution.builder()
                .userId(member.getUsrId()).type(type).amount(req.amount()).date(date).period(period)
                .method(method).ref(ref).source("MANUAL").recordedBy(me.getUsrId()).recordedAt(LocalDateTime.now()).build());
        log.info("User {} recorded contribution {} of {} ({}) for user {}, ref {}", me.getUsrId(), c.getId(), c.getAmount(), type, member.getUsrId(), ref);

        Map<Long, String> names = Map.of(member.getUsrId(), (member.getFirstname() + " " + member.getLastname()).trim(),
                me.getUsrId(), (me.getFirstname() + " " + me.getLastname()).trim());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponseWrapper.success("Contribution recorded", toMap(c, names::get)));
    }

    private static Map<String, Object> toMap(Contribution c, Function<Long, String> name) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("userId", c.getUserId());
        m.put("name", Optional.ofNullable(name.apply(c.getUserId())).orElse("Former member"));
        m.put("period", c.getPeriod());
        m.put("date", c.getDate().toString());
        m.put("type", c.getType().name().toLowerCase());
        m.put("amount", c.getAmount());
        m.put("method", c.getMethod());
        m.put("ref", c.getRef());
        m.put("recordedBy", c.getRecordedBy() == null ? null : name.apply(c.getRecordedBy()));
        return m;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
