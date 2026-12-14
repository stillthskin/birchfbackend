package com.birch.site.loan.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** Shape the front end expects (see birch README): statuses in lower case, dates as yyyy-MM-dd. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanResponse {
    private Long id;
    private Long applicantId;
    private String applicantName;
    /** Not stored yet: users have no salary field. */
    private BigDecimal applicantSalary;
    private BigDecimal applicantSavings;
    private BigDecimal amount;
    private int months;
    private String purpose;
    private String createdAt;
    private String status;
    private List<Guarantor> guarantors;
    private Long decidedBy;
    private String decidedByName;
    private String decidedAt;
    private String decisionNote;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Guarantor {
        private Long userId;
        private String name;
        private String status;
    }
}
