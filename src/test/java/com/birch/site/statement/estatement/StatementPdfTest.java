package com.birch.site.statement.estatement;

import com.birch.site.contribution.Contribution;
import com.birch.site.contribution.ContributionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class StatementPdfTest {

    @Test
    void rendersAPdf() throws Exception {
        List<Contribution> list = new ArrayList<>();
        for (int m = 1; m <= 14; m++) {
            YearMonth ym = YearMonth.of(2025, 11).plusMonths(m);
            list.add(Contribution.builder().userId(12L).period(ym.toString()).date(ym.atDay(5)).type(ContributionType.MONTHLY)
                    .amount(new BigDecimal("8500")).method("M-Pesa Paybill").ref("SLK4H7XQ" + (10 + m)).build());
        }
        list.add(Contribution.builder().userId(12L).period("2026-03").date(LocalDate.of(2026, 3, 18)).type(ContributionType.VOLUNTARY)
                .amount(new BigDecimal("5000")).method("Cash").ref("RCPT-001").build());
        byte[] pdf = StatementPdf.render(new StatementPdf.Data("Birch SACCO", "STABCDEFGHJKMNPQ", "https://birch.example/?verify=STABCDEFGHJKMNPQ",
                "Jane Wanjiku", "BIR00012", "254712345678", "jane@x.test", YearMonth.of(2025, 12), YearMonth.of(2027, 1),
                LocalDateTime.now(), list, List.of(), BigDecimal.ZERO));
        assertTrue(pdf.length > 1000 && new String(pdf, 0, 5).equals("%PDF-"));
        String out = System.getProperty("statement.out");
        if (out != null) Files.write(Path.of(out), pdf);
    }
}
