package com.birch.site.statement.imports;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One credit line read from a bank statement.
 * @param ref       M-Pesa code if one was found, else the bank reference, else a fingerprint of the line
 * @param bankRef   the bank's reference column, if different from ref
 * @param matchText every text column of the line, used to find the member
 */
public record StatementRow(int line, LocalDate date, BigDecimal amount, String ref, String bankRef,
                           String narrative, String matchText) {}
