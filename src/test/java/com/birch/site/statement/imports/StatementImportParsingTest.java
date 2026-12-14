package com.birch.site.statement.imports;

import com.birch.site.user.MemberNumber;
import com.birch.site.user.User;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Plain unit tests: no Spring context, no database. */
class StatementImportParsingTest {

    private static User u(long id, String first, String last, String phone) {
        return u(id, id, first, last, phone);
    }

    private static User u(long id, long memberNumber, String first, String last, String phone) {
        return User.builder().usrId(id).memberNo(MemberNumber.format(memberNumber)).firstname(first).lastname(last).phoneNumber(phone).email(first + "@x.test").username(first).password("x").build();
    }

    private final MemberMatcher matcher = new MemberMatcher(List.of(
            u(12, "Jane", "Wanjiku", "254712345678"),
            u(15, "Peter", "Otieno", "0722111222"),
            u(16, "Peter", "Kamau", "0733000111"),
            u(20, "Amina", "Hassan", "0700444555"),
            u(41, 3, "Gladys", "Kipkechem", "0700999888")));

    @Test
    void memberNumberIsTheStoredOneNotTheUserId() {
        assertEquals(41L, matcher.match("MPESA DEPOSIT BIR00003").userId());
        assertEquals(41L, matcher.match("MEM 3 contribution").userId());
        assertNull(matcher.match("BIR00041").userId());
    }

    @Test
    void parsesBankCsvWithPreambleAndSkipsDebits() throws Exception {
        String csv = """
                Bank of Africa Kenya
                Account,0123456789
                Period,01/11/2026 - 30/11/2026

                Transaction Date,Value Date,Reference,Narrative,Debit,Credit,Balance
                05/11/2026,05/11/2026,FT2631000001,"MPESA C2B SLK4H7XQ2P 254712345678 JANE WANJIKU ACC 0123456789#BIR00012",,"8,500.00","108,500.00"
                06/11/2026,06/11/2026,FT2631000002,BANK CHARGES,150.00,,"108,350.00"
                07/11/2026,07/11/2026,FT2631000003,MPESA C2B SLM9K2PQ7R 0722***222 PETER OTIENO,,"5,000.00","113,350.00"
                """;
        StatementParser.Result r = StatementParser.parse("nov.csv", csv.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, r.credits().size());
        assertEquals(1, r.skipped());
        StatementRow first = r.credits().get(0);
        assertEquals(LocalDate.of(2026, 11, 5), first.date());
        assertEquals(0, new BigDecimal("8500").compareTo(first.amount()));
        assertEquals("SLK4H7XQ2P", first.ref(), "M-Pesa code is the main reference");
        assertEquals("FT2631000001", first.bankRef());
        assertEquals(12L, matcher.match(first.matchText()).userId());
        assertEquals("member number", matcher.match(first.matchText()).by());
        assertEquals("phone", matcher.match(r.credits().get(1).matchText()).by());
        assertEquals(15L, matcher.match(r.credits().get(1).matchText()).userId());
    }

    @Test
    void singleSignedAmountColumnAndOtherDateFormats() throws Exception {
        String csv = "Date;Description;Amount\n3-Dec-2026;Deposit AMINA HASSAN;2 000\n4-Dec-2026;Transfer out;-500\n";
        StatementParser.Result r = StatementParser.parse("dec.csv", csv.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, r.credits().size());
        assertEquals(LocalDate.of(2026, 12, 3), r.credits().get(0).date());
        assertTrue(r.credits().get(0).ref().startsWith("ST-"), "no reference column: a fingerprint is used");
        assertEquals(20L, matcher.match(r.credits().get(0).matchText()).userId());
        assertEquals("name", matcher.match(r.credits().get(0).matchText()).by());
    }

    @Test
    void fingerprintIsStableSoTheSameLineIsADuplicate() throws Exception {
        String csv = "Date,Details,Credit\n2026-12-01,CASH DEPOSIT ID 20,1000\n";
        String a = StatementParser.parse("a.csv", csv.getBytes()).credits().get(0).ref();
        String b = StatementParser.parse("b.csv", csv.getBytes()).credits().get(0).ref();
        assertEquals(a, b);
    }

    @Test
    void matcherSignals() {
        assertEquals(20L, matcher.match("CASH DEPOSIT MEMBER NO 20").userId());
        assertEquals(12L, matcher.match("0123456789#12").userId());
        assertEquals(12L, matcher.match("bir-12 something").userId());
        MemberMatcher.Match amb = matcher.match("PETER deposit");
        assertNull(amb.userId(), "first name alone is not enough");
        MemberMatcher.Match two = matcher.match("PAYMENT FOR PETER OTIENO AND PETER KAMAU");
        assertNull(two.userId());
        assertEquals(List.of(15L, 16L), two.candidates().stream().sorted().toList());
        assertNull(matcher.match("BIR00999 unknown member").userId());
    }

    @Test
    void amounts() {
        assertEquals(0, new BigDecimal("1234.5").compareTo(StatementParser.parseAmount("KES 1,234.50")));
        assertTrue(StatementParser.parseAmount("(200.00)").signum() < 0);
        assertNull(StatementParser.parseAmount("n/a"));
    }
}
