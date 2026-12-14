package com.birch.site.contribution;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A confirmed payment into a member's savings. Created by the server when a payment succeeds. */
@Entity
@Table(name = "contributions", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Contribution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** Month it counts for, e.g. "2026-11". */
    @Column(nullable = false, length = 7)
    private String period;

    @Column(nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContributionType type;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(length = 30)
    private String method;

    /** Payment reference, e.g. the M-Pesa receipt number. */
    @Column(length = 40, unique = true)
    private String ref;

    /** Admin who recorded it by hand (null when created by a payment callback). */
    private Long recordedBy;

    private java.time.LocalDateTime recordedAt;

    /** Where it came from: MANUAL (admin form), STATEMENT (bank statement import) or PAYMENT (payment callback). */
    @Column(length = 20)
    private String source;

    /** The bank's own reference when it differs from ref (ref holds the M-Pesa code when there is one). */
    @Column(length = 60, unique = true)
    private String bankRef;

    /** The statement import this row came from, if any. */
    private Long importId;

    @Column(length = 300)
    private String narrative;
}
