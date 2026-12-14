package com.birch.site.statement.estatement;

import com.birch.site.contribution.Contribution;
import com.birch.site.contribution.ContributionRepository;
import com.birch.site.contribution.ContributionType;
import com.birch.site.loan.LoanRepository;
import com.birch.site.loan.LoanService;
import com.birch.site.user.MemberNumber;
import com.birch.site.user.User;
import com.birch.site.user.UserRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class EStatementService {

    /** No 0/O or 1/I/L, so a statement number read aloud or typed is not mistaken. */
    private static final char[] CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ContributionRepository contributions;
    private final LoanRepository loans;
    private final LoanService loanService;
    private final IssuedStatementRepository issued;
    private final UserRepository users;
    private final JavaMailSender mailSender;

    @Value("${app.public-url:https://birch.denniskenda.com}")
    private String publicUrl;
    @Value("${app.org-name:Birch SACCO}")
    private String orgName;
    @Value("${spring.mail.username:}")
    private String mailFrom;

    public record Issued(byte[] pdf, IssuedStatement record) {
        public String fileName(User u) {
            return "statement-" + MemberNumber.of(u.getUsrId()) + "-" + record.getFromPeriod() + "-to-" + record.getToPeriod() + ".pdf";
        }
    }

    @Transactional
    public Issued issue(User member, String from, String to, String channel) {
        YearMonth now = YearMonth.now();
        YearMonth f = parse(from, YearMonth.of(now.getYear(), 1)), t = parse(to, now);
        if (t.isAfter(now)) t = now;
        if (f.isAfter(t)) throw new IllegalArgumentException("The start month must be before the end month.");
        if (f.plusYears(10).isBefore(t)) throw new IllegalArgumentException("A statement can cover at most 10 years.");

        List<Contribution> list = contributions.findByUserIdAndPeriodBetweenOrderByDateAscIdAsc(member.getUsrId(), f.toString(), t.toString());
        String code = newCode();
        LocalDateTime at = LocalDateTime.now();
        byte[] pdf = StatementPdf.render(new StatementPdf.Data(orgName, code, verifyUrl(code),
                (nz(member.getFirstname()) + " " + nz(member.getLastname())).trim(), MemberNumber.of(member.getUsrId()),
                member.getPhoneNumber(), member.getEmail(), f, t, at, list,
                loans.findByApplicantIdOrderByCreatedAtDesc(member.getUsrId()),
                loanService.guaranteedByUser().getOrDefault(member.getUsrId(), BigDecimal.ZERO)));

        BigDecimal monthly = StatementPdf.sum(list, ContributionType.MONTHLY), voluntary = StatementPdf.sum(list, ContributionType.VOLUNTARY);
        IssuedStatement rec = issued.save(IssuedStatement.builder()
                .code(code).userId(member.getUsrId()).fromPeriod(f.toString()).toPeriod(t.toString())
                .monthlyTotal(monthly).voluntaryTotal(voluntary).total(monthly.add(voluntary)).payments(list.size())
                .pdfSha256(sha256(pdf)).channel(channel).issuedAt(at).build());
        log.info("Issued statement {} to user {} for {}..{} via {}", code, member.getUsrId(), f, t, channel);
        return new Issued(pdf, rec);
    }

    /** Sends the statement to the member's registered email only, never to an address given in the request. */
    @Transactional
    public String email(User member, String from, String to) {
        if (member.getEmail() == null || member.getEmail().isBlank()) throw new IllegalArgumentException("Your account has no email address.");
        Issued s = issue(member, from, to, "EMAIL");
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, true, "UTF-8");
            if (!mailFrom.isBlank()) h.setFrom(mailFrom, orgName);
            h.setTo(member.getEmail());
            h.setSubject(orgName + " statement " + s.record().getFromPeriod() + " to " + s.record().getToPeriod());
            h.setText("Hello " + nz(member.getFirstname()) + ",\n\n"
                    + "Your contribution statement is attached (statement no. " + s.record().getCode() + ").\n"
                    + "Total contributions in this period: " + StatementPdf.money(s.record().getTotal()) + ".\n\n"
                    + "Anyone can check that it is genuine by scanning the QR code on it or opening:\n" + verifyUrl(s.record().getCode()) + "\n\n"
                    + orgName);
            h.addAttachment(s.fileName(member), new ByteArrayResource(s.pdf()), "application/pdf");
            mailSender.send(msg);
        } catch (MessagingException | MailException | java.io.UnsupportedEncodingException e) {
            log.error("Could not email statement {} to user {}: {}", s.record().getCode(), member.getUsrId(), e.getMessage());
            throw new IllegalStateException("We could not send the email right now. Download the statement instead, or try again later.");
        }
        return member.getEmail();
    }

    /** Public: what anyone holding the statement may see. */
    public Map<String, Object> verify(String code) {
        String c = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        IssuedStatement s = issued.findByCode(c).orElseThrow(() -> new NoSuchElementException("We did not issue a statement with this number. It may be fake."));
        User u = users.findById(BigDecimal.valueOf(s.getUserId())).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("valid", true);
        m.put("code", s.getCode());
        m.put("orgName", orgName);
        m.put("memberName", u == null ? "Former member" : (nz(u.getFirstname()) + " " + nz(u.getLastname())).trim());
        m.put("memberNo", MemberNumber.of(s.getUserId()));
        m.put("from", s.getFromPeriod());
        m.put("to", s.getToPeriod());
        m.put("monthlyTotal", s.getMonthlyTotal());
        m.put("voluntaryTotal", s.getVoluntaryTotal());
        m.put("total", s.getTotal());
        m.put("payments", s.getPayments());
        m.put("issuedAt", s.getIssuedAt().toString());
        m.put("sha256", s.getPdfSha256());
        return m;
    }

    private String verifyUrl(String code) {
        return publicUrl.replaceAll("/+$", "") + "/?verify=" + code;
    }

    private String newCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder sb = new StringBuilder("ST");
            for (int i = 0; i < 14; i++) sb.append(CODE_CHARS[RANDOM.nextInt(CODE_CHARS.length)]);
            if (!issued.existsByCode(sb.toString())) return sb.toString();
        }
        throw new IllegalStateException("Could not create a statement number. Please try again.");
    }

    private static YearMonth parse(String s, YearMonth dflt) {
        if (s == null || s.isBlank()) return dflt;
        try { return YearMonth.parse(s.trim()); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("Months must look like 2026-01."); }
    }

    private static String sha256(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
