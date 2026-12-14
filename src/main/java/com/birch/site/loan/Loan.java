package com.birch.site.loan;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A loan application. Approval has two stages:
 * approver 1 = both guarantors accept (PENDING -> REVIEW),
 * approver 2 = an ADMIN or SUPER_ADMIN approves or rejects (REVIEW -> APPROVED / REJECTED).
 */
@Entity
@Table(name = "loans", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long applicantId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private int months;

    @Column(nullable = false, length = 300)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private LoanStatus status = LoanStatus.PENDING;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    /** Set when both guarantors have accepted (approver 1 done). */
    private LocalDateTime guarantorsApprovedAt;

    /** The admin who approved or rejected it (approver 2). */
    private Long decidedBy;
    private LocalDateTime decidedAt;
    @Column(length = 300)
    private String decisionNote;

    @OneToMany(mappedBy = "loan", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id")
    @Builder.Default
    private List<LoanGuarantor> guarantors = new ArrayList<>();

    /** Guards against two people answering the same loan at the same moment. */
    @Version
    private Long version;
}
