package com.birch.site.statement.estatement;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A record of every e-statement issued. The QR code on the PDF carries {@link #code};
 * the public verify page looks it up and shows these figures, plus the PDF's SHA-256 so a copy can be checked byte for byte.
 */
@Entity
@Table(name = "issued_statements", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IssuedStatement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Random, unguessable statement number printed on the PDF and in the QR code. */
    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 7)
    private String fromPeriod;

    @Column(nullable = false, length = 7)
    private String toPeriod;

    @Column(precision = 14, scale = 2)
    private BigDecimal monthlyTotal;

    @Column(precision = 14, scale = 2)
    private BigDecimal voluntaryTotal;

    @Column(precision = 14, scale = 2)
    private BigDecimal total;

    private int payments;

    @Column(length = 64)
    private String pdfSha256;

    /** DOWNLOAD or EMAIL. */
    @Column(length = 10)
    private String channel;

    private LocalDateTime issuedAt;
}
