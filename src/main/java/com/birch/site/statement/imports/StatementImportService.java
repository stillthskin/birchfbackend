package com.birch.site.statement.imports;

import com.birch.site.contribution.Contribution;
import com.birch.site.contribution.ContributionRepository;
import com.birch.site.contribution.ContributionType;
import com.birch.site.user.MemberNumber;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import com.birch.site.user.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Bank statement import in two steps: preview (read the file, match members, flag duplicates, nothing saved)
 * and import (save the rows the admin confirmed, checking duplicates again).
 * Duplicates: a row is skipped if its M-Pesa code or bank reference is already recorded, or appears twice in the batch.
 * Type: the first payment of a member in a month counts as that month's monthly contribution, the rest as voluntary.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StatementImportService {

    private static final Set<String> TYPES = Set.of("monthly", "voluntary");

    private final ContributionRepository contributions;
    private final UserRepository users;
    private final StatementImportRepository imports;

    // ---------- preview ----------

    public Map<String, Object> preview(MultipartFile file, User admin) throws IOException {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose the statement file to upload.");
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("statement");
        String lower = name.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".csv") || lower.endsWith(".xlsx") || lower.endsWith(".xls") || lower.endsWith(".txt"))) {
            throw new IllegalArgumentException("Upload the statement as CSV or Excel (.csv, .xlsx, .xls). PDF statements cannot be read: ask the bank for a CSV or Excel export.");
        }
        byte[] bytes = file.getBytes();
        String sha = sha256(bytes);
        StatementParser.Result parsed = StatementParser.parse(name, bytes);

        List<User> active = users.findAll().stream().filter(u -> u.getUsrStatus() == UserStatus.ACTIVE).toList();
        Map<Long, User> byId = active.stream().collect(Collectors.toMap(User::getUsrId, u -> u));
        MemberMatcher matcher = new MemberMatcher(active);

        List<StatementRow> rows = new ArrayList<>(parsed.credits());
        rows.sort(Comparator.comparing(StatementRow::date).thenComparing(StatementRow::line));

        Set<String> seen = new HashSet<>();
        Set<String> monthlyTaken = new HashSet<>();
        List<Map<String, Object>> out = new ArrayList<>();
        for (StatementRow r : rows) {
            MemberMatcher.Match match = matcher.match(r.matchText());
            String period = YearMonth.from(r.date()).toString();
            String status;
            String reason = null;
            if (contributions.referenceUsed(r.ref()) || contributions.referenceUsed(r.bankRef())) {
                status = "duplicate"; reason = "Already recorded";
            } else if (!seen.add(r.ref()) || (r.bankRef() != null && !seen.add("B:" + r.bankRef()))) {
                status = "duplicate"; reason = "Appears twice in this file";
            } else if (match.userId() != null) {
                status = "new";
            } else {
                status = match.candidates().isEmpty() ? "unmatched" : "ambiguous";
            }
            String type = "voluntary";
            if (match.userId() != null && !"duplicate".equals(status)) type = monthlyFor(match.userId(), period, monthlyTaken) ? "monthly" : "voluntary";

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("line", r.line());
            m.put("date", r.date().toString());
            m.put("period", period);
            m.put("amount", r.amount());
            m.put("ref", r.ref());
            m.put("bankRef", r.bankRef());
            m.put("narrative", r.narrative());
            m.put("userId", match.userId());
            m.put("memberName", match.userId() == null ? null : fullName(byId.get(match.userId())));
            m.put("memberNo", match.userId() == null ? null : MemberNumber.of(byId.get(match.userId())));
            m.put("matchedBy", match.by());
            m.put("candidates", match.candidates().stream().map(id -> Map.of("id", id, "name", fullName(byId.get(id)), "memberNo", MemberNumber.of(byId.get(id)))).toList());
            m.put("status", status);
            m.put("reason", reason);
            m.put("type", type);
            m.put("selfPayment", Objects.equals(match.userId(), admin.getUsrId()));
            out.add(m);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("fileName", name);
        res.put("fileSha256", sha);
        res.put("previousImports", imports.findByFileSha256OrderByUploadedAtDesc(sha).stream()
                .map(i -> Map.of("id", i.getId(), "uploadedAt", i.getUploadedAt().toString(), "rowsImported", i.getRowsImported())).toList());
        res.put("columns", parsed.columns());
        res.put("skippedLines", parsed.skipped());
        res.put("rows", out);
        return res;
    }

    private boolean monthlyFor(Long userId, String period, Set<String> taken) {
        String key = userId + "|" + period;
        if (taken.contains(key) || contributions.existsByUserIdAndPeriodAndType(userId, period, ContributionType.MONTHLY)) return false;
        taken.add(key);
        return true;
    }

    // ---------- import ----------

    public record ImportRow(Integer line, String date, BigDecimal amount, String ref, String bankRef, String narrative,
                            Long userId, String type, String period) {}

    public record ImportRequest(String fileName, String fileSha256, List<ImportRow> rows) {}

    @Transactional
    public Map<String, Object> importRows(ImportRequest req, User admin) {
        if (req == null || req.rows() == null || req.rows().isEmpty()) throw new IllegalArgumentException("Choose at least one line to import.");
        if (req.rows().size() > 20_000) throw new IllegalArgumentException("Too many lines in one import.");

        StatementImport batch = imports.save(StatementImport.builder()
                .fileName(truncate(req.fileName(), 200)).fileSha256(truncate(req.fileSha256(), 64))
                .uploadedBy(admin.getUsrId()).uploadedAt(LocalDateTime.now()).amountImported(BigDecimal.ZERO).build());

        Map<Long, User> active = users.findAll().stream().filter(u -> u.getUsrStatus() == UserStatus.ACTIVE)
                .collect(Collectors.toMap(User::getUsrId, u -> u));
        Set<String> seen = new HashSet<>();
        Set<String> monthlyTaken = new HashSet<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        int imported = 0, converted = 0;
        BigDecimal total = BigDecimal.ZERO;
        Map<String, BigDecimal> byPeriod = new TreeMap<>();

        for (ImportRow r : req.rows()) {
            String problem;
            LocalDate date = null;
            String ref = r.ref() == null ? null : r.ref().trim().toUpperCase(Locale.ROOT);
            String bankRef = r.bankRef() == null || r.bankRef().isBlank() ? null : r.bankRef().trim().toUpperCase(Locale.ROOT);
            try { date = LocalDate.parse(String.valueOf(r.date())); } catch (DateTimeParseException ignored) { }
            String period = null;
            try { period = r.period() == null || r.period().isBlank() ? (date == null ? null : YearMonth.from(date).toString()) : YearMonth.parse(r.period().trim()).toString(); }
            catch (DateTimeParseException ignored) { }

            if (r.userId() == null || !active.containsKey(r.userId())) problem = "No active member chosen";
            else if (r.userId().equals(admin.getUsrId())) problem = "Your own payment: another administrator must import it";
            else if (date == null || date.isAfter(LocalDate.now())) problem = "Date is missing or in the future";
            else if (period == null) problem = "Month is not valid";
            else if (r.amount() == null || r.amount().signum() <= 0 || r.amount().scale() > 2) problem = "Amount is not valid";
            else if (ref == null || ref.isBlank() || ref.length() > 40 || (bankRef != null && bankRef.length() > 60)) problem = "Reference is missing or too long";
            else if (!TYPES.contains(String.valueOf(r.type()).toLowerCase(Locale.ROOT))) problem = "Type must be monthly or voluntary";
            else if (contributions.referenceUsed(ref) || contributions.referenceUsed(bankRef)) problem = "Already recorded";
            else if (!seen.add(ref) || (bankRef != null && !seen.add("B:" + bankRef))) problem = "Appears twice in this import";
            else problem = null;

            if (problem != null) {
                skipped.add(Map.of("line", r.line() == null ? 0 : r.line(), "ref", String.valueOf(ref), "reason", problem));
                continue;
            }

            ContributionType type = ContributionType.valueOf(r.type().toUpperCase(Locale.ROOT));
            String key = r.userId() + "|" + period;
            if (type == ContributionType.MONTHLY && (monthlyTaken.contains(key) || contributions.existsByUserIdAndPeriodAndType(r.userId(), period, ContributionType.MONTHLY))) {
                type = ContributionType.VOLUNTARY;
                converted++;
            }
            if (type == ContributionType.MONTHLY) monthlyTaken.add(key);

            contributions.save(Contribution.builder()
                    .userId(r.userId()).type(type).amount(r.amount()).date(date).period(period)
                    .method("M-Pesa Paybill").ref(ref).bankRef(bankRef).narrative(truncate(r.narrative(), 300))
                    .source("STATEMENT").importId(batch.getId()).recordedBy(admin.getUsrId()).recordedAt(LocalDateTime.now())
                    .build());
            imported++;
            total = total.add(r.amount());
            byPeriod.merge(period, r.amount(), BigDecimal::add);
        }

        batch.setRowsImported(imported);
        batch.setAmountImported(total);
        imports.save(batch);
        log.info("User {} imported statement {} ({}): {} rows, {} skipped, total {}", admin.getUsrId(), batch.getId(), req.fileName(), imported, skipped.size(), total);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("importId", batch.getId());
        res.put("imported", imported);
        res.put("amount", total);
        res.put("recordedAsVoluntary", converted);
        res.put("byPeriod", byPeriod.entrySet().stream().map(e -> Map.of("period", e.getKey(), "amount", e.getValue())).toList());
        res.put("skipped", skipped);
        return res;
    }

    private static String fullName(User u) {
        return u == null ? "" : ((u.getFirstname() == null ? "" : u.getFirstname()) + " " + (u.getLastname() == null ? "" : u.getLastname())).trim();
    }

    private static String truncate(String s, int n) {
        return s == null ? null : s.length() <= n ? s : s.substring(0, n);
    }

    private static String sha256(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
