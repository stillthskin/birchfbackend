package com.birch.site.loan;

import com.birch.site.contribution.ContributionRepository;
import com.birch.site.loan.dtos.ApplyLoanRequest;
import com.birch.site.loan.dtos.LoanResponse;
import com.birch.site.user.Role;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Loan applications and their two-stage approval:
 * approver 1 = the two guarantors, approver 2 = an ADMIN or SUPER_ADMIN.
 * Rules match the front end (src/lib.js): borrow up to 3x your contributions,
 * each guarantor covers half the loan from savings not already guaranteed.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoanService {

    public static final BigDecimal LOAN_MULTIPLE = BigDecimal.valueOf(3);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final Set<Role> DECIDERS = EnumSet.of(Role.ADMIN, Role.SUPER_ADMIN);

    private final LoanRepository loans;
    private final UserRepository users;
    private final ContributionRepository contributions;

    public static boolean canDecide(User u) {
        return u.getRole() != null && DECIDERS.contains(u.getRole());
    }

    /** Admins see every loan; everyone else sees loans they applied for or guarantee. */
    @Transactional(readOnly = true)
    public List<LoanResponse> list(User me) {
        List<Loan> list = canDecide(me) ? loans.findAllByOrderByCreatedAtDesc() : loans.findVisibleTo(me.getUsrId());
        return toResponses(list);
    }

    @Transactional
    public LoanResponse apply(ApplyLoanRequest req, User me) {
        BigDecimal amount = req.getAmount();
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Enter the amount you want to borrow.");
        if (req.getMonths() == null || req.getMonths() < 1 || req.getMonths() > 60) throw new IllegalArgumentException("Choose a repayment period between 1 and 60 months.");
        if (req.getPurpose() == null || req.getPurpose().isBlank()) throw new IllegalArgumentException("Say what the loan is for.");
        if (req.getPurpose().trim().length() > 300) throw new IllegalArgumentException("Keep the purpose under 300 characters.");

        List<Long> ids = req.getGuarantorIds() == null ? List.of() : req.getGuarantorIds();
        if (ids.size() != 2 || ids.contains(null) || new HashSet<>(ids).size() != 2) throw new IllegalArgumentException("Choose 2 different guarantors.");
        if (ids.contains(me.getUsrId())) throw new IllegalArgumentException("You cannot guarantee your own loan.");

        BigDecimal limit = contributions.savingsOf(me.getUsrId()).multiply(LOAN_MULTIPLE);
        if (amount.compareTo(limit) > 0) throw new IllegalArgumentException("Amount is above your loan limit of KES " + limit.setScale(0, RoundingMode.DOWN) + ".");

        BigDecimal half = amount.divide(TWO, 2, RoundingMode.HALF_UP);
        Map<Long, BigDecimal> guaranteed = guaranteedByUser();
        for (Long id : ids) {
            User g = users.findById(BigDecimal.valueOf(id)).orElseThrow(() -> new IllegalArgumentException("One of the guarantors was not found."));
            if (g.getUsrStatus() != UserStatus.ACTIVE) throw new IllegalArgumentException(fullName(g) + " is not an active member.");
            BigDecimal free = contributions.savingsOf(id).subtract(guaranteed.getOrDefault(id, BigDecimal.ZERO));
            if (free.compareTo(half) < 0) throw new IllegalArgumentException(fullName(g) + " cannot cover half of this loan.");
        }

        Loan loan = Loan.builder()
                .applicantId(me.getUsrId())
                .amount(amount)
                .months(req.getMonths())
                .purpose(req.getPurpose().trim())
                .status(LoanStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        ids.forEach(id -> loan.getGuarantors().add(LoanGuarantor.builder().loan(loan).userId(id).status(GuarantorStatus.WAITING).build()));
        Loan saved = loans.save(loan);
        log.info("User {} applied for loan {} of {} with guarantors {}", me.getUsrId(), saved.getId(), amount, ids);
        return toResponses(List.of(saved)).get(0);
    }

    /** Approver 1: a guarantor accepts or declines. Both accepting moves the loan to REVIEW. */
    @Transactional
    public LoanResponse respondGuarantee(Long loanId, boolean accept, User me) {
        Loan loan = get(loanId);
        LoanGuarantor g = loan.getGuarantors().stream().filter(x -> x.getUserId().equals(me.getUsrId())).findFirst()
                .orElseThrow(() -> new AccessDeniedException("You are not a guarantor on this loan."));
        if (g.getStatus() != GuarantorStatus.WAITING || loan.getStatus() != LoanStatus.PENDING) {
            throw new IllegalStateException("This request can no longer be answered.");
        }
        if (accept) {
            BigDecimal half = loan.getAmount().divide(TWO, 2, RoundingMode.HALF_UP);
            // Their own share of this loan is already counted in what they guarantee, so add it back.
            BigDecimal free = contributions.savingsOf(me.getUsrId())
                    .subtract(guaranteedByUser().getOrDefault(me.getUsrId(), BigDecimal.ZERO)).add(half);
            if (free.compareTo(half) < 0) throw new IllegalArgumentException("Your free savings no longer cover half of this loan.");
        }
        g.setStatus(accept ? GuarantorStatus.ACCEPTED : GuarantorStatus.DECLINED);
        g.setRespondedAt(LocalDateTime.now());
        if (!accept) {
            loan.setStatus(LoanStatus.DECLINED);
        } else if (loan.getGuarantors().stream().allMatch(x -> x.getStatus() == GuarantorStatus.ACCEPTED)) {
            loan.setStatus(LoanStatus.REVIEW);
            loan.setGuarantorsApprovedAt(LocalDateTime.now());
        }
        log.info("Guarantor {} {} loan {}", me.getUsrId(), accept ? "accepted" : "declined", loanId);
        return toResponses(List.of(loans.save(loan))).get(0);
    }

    /** Approver 2: an ADMIN or SUPER_ADMIN approves or rejects a loan both guarantors accepted. */
    @Transactional
    public LoanResponse decide(Long loanId, boolean approve, String note, User me) {
        if (!canDecide(me)) throw new AccessDeniedException("Only an administrator can approve loans.");
        Loan loan = get(loanId);
        if (loan.getStatus() != LoanStatus.REVIEW) throw new IllegalStateException("This loan is not waiting for a decision.");
        if (loan.getApplicantId().equals(me.getUsrId()) || loan.getGuarantors().stream().anyMatch(x -> x.getUserId().equals(me.getUsrId()))) {
            throw new AccessDeniedException("You cannot decide a loan you applied for or guarantee. Ask another administrator.");
        }
        loan.setStatus(approve ? LoanStatus.APPROVED : LoanStatus.REJECTED);
        loan.setDecidedBy(me.getUsrId());
        loan.setDecidedAt(LocalDateTime.now());
        loan.setDecisionNote(note == null || note.isBlank() ? null : note.trim());
        log.info("Admin {} {} loan {}", me.getUsrId(), approve ? "approved" : "rejected", loanId);
        return toResponses(List.of(loans.save(loan))).get(0);
    }

    /** Amount each member currently stands behind, by user id. */
    public Map<Long, BigDecimal> guaranteedByUser() {
        return toMap(loans.guaranteedByUser(LoanStatus.ACTIVE));
    }

    static Map<Long, BigDecimal> toMap(List<Object[]> rows) {
        Map<Long, BigDecimal> m = new HashMap<>();
        for (Object[] r : rows) m.put(((Number) r[0]).longValue(), r[1] instanceof BigDecimal b ? b : new BigDecimal(r[1].toString()));
        return m;
    }

    private Loan get(Long id) {
        return loans.findById(id).orElseThrow(() -> new NoSuchElementException("Loan not found."));
    }

    private List<LoanResponse> toResponses(List<Loan> list) {
        Set<BigDecimal> ids = new HashSet<>();
        list.forEach(l -> {
            ids.add(BigDecimal.valueOf(l.getApplicantId()));
            if (l.getDecidedBy() != null) ids.add(BigDecimal.valueOf(l.getDecidedBy()));
            l.getGuarantors().forEach(g -> ids.add(BigDecimal.valueOf(g.getUserId())));
        });
        Map<Long, User> byId = users.findAllById(ids).stream().collect(Collectors.toMap(User::getUsrId, Function.identity()));
        Map<Long, BigDecimal> savings = toMap(contributions.savingsByUser());
        Function<Long, String> name = id -> id == null ? null : Optional.ofNullable(byId.get(id)).map(LoanService::fullName).orElse("Former member");

        return list.stream().map(l -> LoanResponse.builder()
                .id(l.getId())
                .applicantId(l.getApplicantId())
                .applicantName(name.apply(l.getApplicantId()))
                .applicantSavings(savings.getOrDefault(l.getApplicantId(), BigDecimal.ZERO))
                .amount(l.getAmount())
                .months(l.getMonths())
                .purpose(l.getPurpose())
                .createdAt(l.getCreatedAt().toLocalDate().toString())
                .status(l.getStatus().name().toLowerCase())
                .guarantors(l.getGuarantors().stream().map(g -> LoanResponse.Guarantor.builder()
                        .userId(g.getUserId()).name(name.apply(g.getUserId())).status(g.getStatus().name().toLowerCase()).build()).toList())
                .decidedBy(l.getDecidedBy())
                .decidedByName(name.apply(l.getDecidedBy()))
                .decidedAt(l.getDecidedAt() == null ? null : l.getDecidedAt().toLocalDate().toString())
                .decisionNote(l.getDecisionNote())
                .build()).toList();
    }

    static String fullName(User u) {
        return ((u.getFirstname() == null ? "" : u.getFirstname()) + " " + (u.getLastname() == null ? "" : u.getLastname())).trim();
    }
}
