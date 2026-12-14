package com.birch.site.loan.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DecisionRequest {
    private Boolean approve;
    /** Optional reason, shown on the loan. */
    private String note;
}
