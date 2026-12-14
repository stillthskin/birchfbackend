package com.birch.site.loan.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApplyLoanRequest {
    private BigDecimal amount;
    private Integer months;
    private String purpose;
    /** Exactly two different active members, not the applicant. */
    private List<Long> guarantorIds;
}
