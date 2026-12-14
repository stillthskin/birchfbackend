package com.birch.site.loan;

/**
 * PENDING: waiting for both guarantors (approver 1).
 * REVIEW: both guarantors accepted, waiting for an admin (approver 2).
 * APPROVED / REJECTED: decided by an admin. DECLINED: a guarantor said no.
 */
public enum LoanStatus {
    PENDING, REVIEW, APPROVED, REJECTED, DECLINED;

    /** Loans that still tie up guarantor savings. */
    public static final java.util.Set<LoanStatus> ACTIVE = java.util.EnumSet.of(PENDING, REVIEW, APPROVED);
}
