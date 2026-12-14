package com.birch.site.statement.imports;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One uploaded bank statement. Rows keep its id in Contribution.importId. */
@Entity
@Table(name = "statement_imports", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StatementImport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 200)
    private String fileName;

    /** SHA-256 of the uploaded file, to warn when the same file comes in again. */
    @Column(length = 64)
    private String fileSha256;

    private Long uploadedBy;

    private LocalDateTime uploadedAt;

    private int rowsImported;

    @Column(precision = 14, scale = 2)
    private BigDecimal amountImported;
}
