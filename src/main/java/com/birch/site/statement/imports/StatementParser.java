package com.birch.site.statement.imports;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a bank statement export (CSV, XLSX or XLS) into credit lines.
 * Statements carry a preamble (bank name, account, period) before the table, so the header row is found by
 * looking for a date column and a credit or amount column. Column names vary by bank, so they are matched by keyword.
 */
public final class StatementParser {

    /** Read-only result of a parse. */
    public record Result(List<StatementRow> credits, int skipped, Map<String, String> columns) {}

    private static final int MAX_ROWS = 20_000;

    /** M-Pesa receipt: 10 letters and digits, starting with a letter, with at least one digit (e.g. SLK4H7XQ2P). */
    static final Pattern MPESA_CODE = Pattern.compile("\\b(?=[A-Z0-9]*\\d)(?!BIR)[A-Z][A-Z0-9]{9}\\b");

    private static final Pattern DATE_PART = Pattern.compile(
            "(\\d{4}-\\d{1,2}-\\d{1,2})|(\\d{4}/\\d{1,2}/\\d{1,2})|(\\d{1,2}[/.\\-]\\d{1,2}[/.\\-]\\d{2,4})"
                    + "|(\\d{1,2}[\\s\\-][A-Za-z]{3,9}[\\s\\-,]+\\d{2,4})|([A-Za-z]{3,9}\\s+\\d{1,2},?\\s+\\d{4})");

    private static final List<DateTimeFormatter> DATE_FORMATS = new ArrayList<>();
    static {
        for (String p : List.of("yyyy-M-d", "yyyy/M/d", "d/M/yyyy", "d-M-yyyy", "d.M.yyyy", "d/M/yy", "d-M-yy", "d.M.yy",
                "d-MMM-yyyy", "d MMM yyyy", "d-MMM-yy", "d MMM yy", "d MMMM yyyy", "d-MMMM-yyyy",
                "MMM d, yyyy", "MMM d yyyy", "MMMM d, yyyy", "MMMM d yyyy", "d MMM, yyyy")) {
            DATE_FORMATS.add(new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.ENGLISH));
        }
    }

    private StatementParser() {}

    public static Result parse(String fileName, byte[] bytes) throws IOException {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        List<List<String>> table = name.endsWith(".xlsx") || name.endsWith(".xls") ? readExcel(bytes) : readCsv(bytes);
        return extract(table);
    }

    // ---------- reading ----------

    private static List<List<String>> readCsv(byte[] bytes) throws IOException {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) text = text.substring(1);
        char delim = guessDelimiter(text);
        List<List<String>> out = new ArrayList<>();
        try (var parser = CSVFormat.DEFAULT.builder().setDelimiter(delim).setIgnoreEmptyLines(true).setTrim(true).build()
                .parse(new StringReader(text))) {
            for (CSVRecord r : parser) {
                if (out.size() >= MAX_ROWS) throw new IllegalArgumentException("The statement has more than " + MAX_ROWS + " lines. Split it into smaller periods.");
                List<String> row = new ArrayList<>();
                r.forEach(row::add);
                out.add(row);
            }
        } catch (java.io.UncheckedIOException e) {
            throw new IllegalArgumentException("This CSV file could not be read. Export the statement again as CSV or Excel.");
        }
        return out;
    }

    private static char guessDelimiter(String text) {
        String head = text.lines().limit(40).reduce("", (a, b) -> a + b + "\n");
        char best = ',';
        long bestCount = -1;
        for (char c : new char[]{',', ';', '\t', '|'}) {
            long n = head.chars().filter(x -> x == c).count();
            if (n > bestCount) { best = c; bestCount = n; }
        }
        return best;
    }

    private static List<List<String>> readExcel(byte[] bytes) throws IOException {
        List<List<String>> out = new ArrayList<>();
        DataFormatter fmt = new DataFormatter(Locale.ENGLISH);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
            for (Row row : sheet) {
                if (out.size() >= MAX_ROWS) throw new IllegalArgumentException("The statement has more than " + MAX_ROWS + " lines. Split it into smaller periods.");
                List<String> cells = new ArrayList<>();
                short last = row.getLastCellNum();
                for (int i = 0; i < Math.max(last, 0); i++) {
                    Cell c = row.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    if (c == null) { cells.add(""); continue; }
                    CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
                    if (t == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
                        cells.add(c.getLocalDateTimeCellValue().toLocalDate().toString());
                    } else if (t == CellType.NUMERIC) {
                        cells.add(BigDecimal.valueOf(c.getNumericCellValue()).toPlainString());
                    } else {
                        cells.add(fmt.formatCellValue(c, eval).trim());
                    }
                }
                out.add(cells);
            }
        } catch (org.apache.poi.EncryptedDocumentException e) {
            throw new IllegalArgumentException("This Excel file is password protected. Remove the password and upload it again.");
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException iae && iae.getMessage() != null && iae.getMessage().startsWith("The statement")) throw iae;
            throw new IllegalArgumentException("This Excel file could not be read. Export the statement again as CSV or Excel.");
        }
        return out;
    }

    // ---------- understanding the table ----------

    private static final class Columns {
        int date = -1, ref = -1, credit = -1, debit = -1, amount = -1, balance = -1;
        final List<Integer> narrative = new ArrayList<>();
        int headerRow = -1;
    }

    private static Result extract(List<List<String>> table) {
        Columns c = findHeader(table);
        if (c == null) {
            throw new IllegalArgumentException("Could not find the transactions table. The statement needs a date column and a credit (paid in) or amount column.");
        }
        List<String> header = table.get(c.headerRow);
        Set<Integer> numeric = new HashSet<>(List.of(c.date, c.credit, c.debit, c.amount, c.balance));

        List<StatementRow> credits = new ArrayList<>();
        int skipped = 0;
        for (int i = c.headerRow + 1; i < table.size(); i++) {
            List<String> row = table.get(i);
            String dateText = cell(row, c.date);
            LocalDate date = parseDate(dateText);
            BigDecimal credit = c.credit >= 0 ? parseAmount(cell(row, c.credit)) : null;
            if (c.credit < 0 && c.amount >= 0) {
                BigDecimal a = parseAmount(cell(row, c.amount));
                credit = a != null && a.signum() > 0 ? a : null;
            }
            if (date == null || credit == null || credit.signum() <= 0) {
                if (row.stream().anyMatch(s -> s != null && !s.isBlank())) skipped++;
                continue;
            }
            StringBuilder narrative = new StringBuilder();
            for (int n : c.narrative) appendText(narrative, cell(row, n));
            StringBuilder match = new StringBuilder();
            for (int k = 0; k < row.size(); k++) if (!numeric.contains(k)) appendText(match, row.get(k));

            String bankRef = clean(cell(row, c.ref));
            String mpesa = null;
            Matcher m = MPESA_CODE.matcher(match.toString().toUpperCase(Locale.ROOT));
            while (m.find()) {
                if (!m.group().equalsIgnoreCase(bankRef)) { mpesa = m.group(); break; }
            }
            if (mpesa == null && bankRef != null && MPESA_CODE.matcher(bankRef.toUpperCase(Locale.ROOT)).matches()) {
                mpesa = bankRef.toUpperCase(Locale.ROOT);
                bankRef = null;
            }
            String ref = mpesa != null ? mpesa
                    : bankRef != null && bankRef.length() <= 40 ? bankRef.toUpperCase(Locale.ROOT)
                    : "ST-" + fingerprint(date + "|" + credit.stripTrailingZeros().toPlainString() + "|" + match.toString().toUpperCase(Locale.ROOT));
            if (bankRef != null && (bankRef.equalsIgnoreCase(ref) || bankRef.length() > 60)) bankRef = null;

            credits.add(new StatementRow(i + 1, date, credit, ref, bankRef == null ? null : bankRef.toUpperCase(Locale.ROOT),
                    truncate(narrative.length() > 0 ? narrative.toString() : match.toString(), 300), match.toString()));
        }
        Map<String, String> cols = new LinkedHashMap<>();
        cols.put("date", name(header, c.date));
        cols.put("credit", c.credit >= 0 ? name(header, c.credit) : name(header, c.amount));
        cols.put("reference", name(header, c.ref));
        cols.put("description", String.join(" + ", c.narrative.stream().map(n -> name(header, n)).toList()));
        return new Result(credits, skipped, cols);
    }

    private static Columns findHeader(List<List<String>> table) {
        for (int r = 0; r < Math.min(table.size(), 40); r++) {
            Columns c = new Columns();
            List<String> row = table.get(r);
            for (int i = 0; i < row.size(); i++) {
                String h = norm(row.get(i));
                if (h.isEmpty()) continue;
                Set<String> words = new HashSet<>(Arrays.asList(h.split(" ")));
                if (c.date < 0 && (h.contains("date") || h.contains("completion time") || h.equals("time"))) c.date = i;
                else if (c.balance < 0 && h.contains("balance")) c.balance = i;
                else if (c.credit < 0 && (h.contains("credit") || h.contains("paid in") || h.contains("deposit") || h.contains("money in") || words.contains("cr"))) c.credit = i;
                else if (c.debit < 0 && (h.contains("debit") || h.contains("withdraw") || h.contains("money out") || h.contains("paid out") || words.contains("dr"))) c.debit = i;
                else if (c.ref < 0 && (h.contains("receipt") || h.contains("reference") || words.contains("ref") || h.contains("transaction id")
                        || h.contains("trans id") || words.contains("txn") || h.contains("cheque") || h.contains("doc no"))) c.ref = i;
                else if (h.contains("narrative") || h.contains("narration") || h.contains("description") || h.contains("details")
                        || h.contains("particulars") || h.contains("remark") || h.contains("memo") || h.contains("other party")) c.narrative.add(i);
                else if (c.amount < 0 && (words.contains("amount") || words.contains("amt"))) c.amount = i;
            }
            if (c.date >= 0 && (c.credit >= 0 || c.amount >= 0)) {
                c.headerRow = r;
                return c;
            }
        }
        return null;
    }

    // ---------- values ----------

    static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        Matcher m = DATE_PART.matcher(s.trim());
        if (!m.find()) return null;
        String d = m.group().replaceAll("\\s+", " ").replace(" ,", ",").trim();
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                LocalDate v = LocalDate.parse(d, f);
                if (v.getYear() < 100) v = v.plusYears(2000);
                return v;
            } catch (DateTimeParseException ignored) { }
        }
        return null;
    }

    static BigDecimal parseAmount(String s) {
        if (s == null) return null;
        String t = s.toUpperCase(Locale.ROOT).replace("KES", "").replace("KSH", "").replace(",", "").replace(" ", "").trim();
        boolean negative = t.startsWith("(") && t.endsWith(")") || t.endsWith("DR") || t.startsWith("-");
        t = t.replaceAll("[()]|CR$|DR$", "").replace("-", "");
        if (t.isEmpty() || !t.matches("\\d+(\\.\\d+)?")) return null;
        BigDecimal v = new BigDecimal(t);
        return negative ? v.negate() : v;
    }

    private static String cell(List<String> row, int i) {
        return i >= 0 && i < row.size() ? row.get(i) : null;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static void appendText(StringBuilder sb, String s) {
        if (s != null && !s.isBlank()) { if (sb.length() > 0) sb.append(" | "); sb.append(s.trim()); }
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String name(List<String> header, int i) {
        return i >= 0 && i < header.size() ? header.get(i).trim() : "";
    }

    private static String truncate(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }

    static String fingerprint(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h).substring(0, 24).toUpperCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
