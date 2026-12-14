package com.birch.site.statement.estatement;

import com.birch.site.contribution.Contribution;
import com.birch.site.contribution.ContributionType;
import com.birch.site.loan.Loan;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;
import java.util.List;

/** Draws a member's contribution statement as a PDF, with a QR code that links to the public verify page. */
final class StatementPdf {

    record Data(String orgName, String code, String verifyUrl, String memberName, String memberNo, String phone, String email,
                YearMonth from, YearMonth to, LocalDateTime issuedAt, List<Contribution> contributions, List<Loan> loans,
                BigDecimal guaranteedForOthers) {}

    private static final Color GREEN = new Color(0x1d, 0x6b, 0x49);
    private static final Color LIGHT = new Color(0xee, 0xf4, 0xf0);
    private static final Color GREY = new Color(0x66, 0x66, 0x66);
    private static final Font H1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, GREEN);
    private static final Font H2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, GREEN);
    private static final Font B = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font N = FontFactory.getFont(FontFactory.HELVETICA, 9);
    private static final Font S = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, GREY);
    private static final Font TH = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private StatementPdf() {}

    static byte[] render(Data d) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 36, 54);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new Footer(d));
        doc.addTitle("Contribution statement " + d.code());
        doc.addAuthor(d.orgName());
        doc.addSubject("Member " + d.memberNo() + ", " + d.from() + " to " + d.to());
        doc.open();

        // Header: details on the left, QR on the right.
        PdfPTable head = new PdfPTable(new float[]{3.2f, 1});
        head.setWidthPercentage(100);
        PdfPCell left = new PdfPCell();
        left.setBorder(Rectangle.NO_BORDER);
        left.addElement(new Paragraph(d.orgName(), H1));
        left.addElement(new Paragraph("Member contribution statement", B));
        left.addElement(spacer(4));
        left.addElement(line("Member", d.memberName() + "  (" + d.memberNo() + ")"));
        if (d.phone() != null) left.addElement(line("Phone", d.phone()));
        if (d.email() != null) left.addElement(line("Email", d.email()));
        left.addElement(line("Period", label(d.from()) + " to " + label(d.to())));
        left.addElement(line("Issued", d.issuedAt().format(STAMP)));
        left.addElement(line("Statement no.", d.code()));
        head.addCell(left);
        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        Image qr = qr(writer, d.verifyUrl(), 92);
        qr.setAlignment(Image.ALIGN_RIGHT);
        right.addElement(qr);
        Paragraph scan = new Paragraph("Scan to verify", S);
        scan.setAlignment(Element.ALIGN_RIGHT);
        right.addElement(scan);
        head.addCell(right);
        doc.add(head);

        // Summary.
        BigDecimal monthly = sum(d.contributions(), ContributionType.MONTHLY), voluntary = sum(d.contributions(), ContributionType.VOLUNTARY);
        doc.add(heading("Summary"));
        PdfPTable sum = table(new float[]{1, 1, 1, 1});
        for (String h : List.of("Monthly", "Voluntary", "Total", "Payments")) sum.addCell(th(h));
        sum.addCell(num(monthly));
        sum.addCell(num(voluntary));
        PdfPCell tot = num(monthly.add(voluntary));
        tot.setPhrase(new Phrase(money(monthly.add(voluntary)), B));
        sum.addCell(tot);
        sum.addCell(cell(String.valueOf(d.contributions().size()), Element.ALIGN_RIGHT));
        doc.add(sum);

        // Month by year.
        doc.add(heading("Contributions by month"));
        List<Integer> years = new ArrayList<>();
        for (int y = d.from().getYear(); y <= d.to().getYear(); y++) years.add(y);
        Map<YearMonth, BigDecimal> byMonth = new HashMap<>();
        for (Contribution c : d.contributions()) byMonth.merge(YearMonth.parse(c.getPeriod()), c.getAmount(), BigDecimal::add);
        float[] w = new float[years.size() + 1];
        Arrays.fill(w, 1);
        w[0] = 1.1f;
        PdfPTable grid = table(w);
        grid.addCell(th("Month"));
        years.forEach(y -> grid.addCell(th(String.valueOf(y))));
        grid.setHeaderRows(1);
        Map<Integer, BigDecimal> yearTotals = new HashMap<>();
        for (Month m : Month.values()) {
            grid.addCell(cell(m.getDisplayName(TextStyle.FULL, Locale.ENGLISH), Element.ALIGN_LEFT));
            for (int y : years) {
                YearMonth ym = YearMonth.of(y, m);
                if (ym.isBefore(d.from()) || ym.isAfter(d.to())) { grid.addCell(cell("", Element.ALIGN_RIGHT)); continue; }
                BigDecimal v = byMonth.getOrDefault(ym, BigDecimal.ZERO);
                yearTotals.merge(y, v, BigDecimal::add);
                grid.addCell(v.signum() == 0 ? cell("-", Element.ALIGN_RIGHT) : num(v));
            }
        }
        PdfPCell yt = cell("Total", Element.ALIGN_LEFT);
        yt.setPhrase(new Phrase("Total", B));
        yt.setBackgroundColor(LIGHT);
        grid.addCell(yt);
        for (int y : years) {
            PdfPCell c = cell(money(yearTotals.getOrDefault(y, BigDecimal.ZERO)), Element.ALIGN_RIGHT);
            c.setPhrase(new Phrase(money(yearTotals.getOrDefault(y, BigDecimal.ZERO)), B));
            c.setBackgroundColor(LIGHT);
            grid.addCell(c);
        }
        doc.add(grid);

        // Every payment.
        doc.add(heading("Payments"));
        if (d.contributions().isEmpty()) {
            doc.add(new Paragraph("No payments in this period.", N));
        } else {
            PdfPTable tx = table(new float[]{1.2f, 0.9f, 0.9f, 1.3f, 1.6f, 1.1f, 1.2f});
            for (String h : List.of("Date", "For month", "Type", "Paid by", "Reference", "Amount", "Running total")) tx.addCell(th(h));
            tx.setHeaderRows(1);
            BigDecimal running = BigDecimal.ZERO;
            for (Contribution c : d.contributions()) {
                running = running.add(c.getAmount());
                tx.addCell(cell(c.getDate().format(DAY), Element.ALIGN_LEFT));
                tx.addCell(cell(c.getPeriod(), Element.ALIGN_LEFT));
                tx.addCell(cell(c.getType() == ContributionType.MONTHLY ? "Monthly" : "Voluntary", Element.ALIGN_LEFT));
                tx.addCell(cell(Objects.toString(c.getMethod(), ""), Element.ALIGN_LEFT));
                tx.addCell(cell(Objects.toString(c.getRef(), ""), Element.ALIGN_LEFT));
                tx.addCell(num(c.getAmount()));
                tx.addCell(num(running));
            }
            doc.add(tx);
        }

        // Loans.
        doc.add(heading("Loans"));
        if (d.loans().isEmpty()) {
            doc.add(new Paragraph("No loan applications.", N));
        } else {
            PdfPTable lt = table(new float[]{1.2f, 1.2f, 0.8f, 2.4f, 1.2f});
            for (String h : List.of("Applied", "Amount", "Months", "Purpose", "Status")) lt.addCell(th(h));
            lt.setHeaderRows(1);
            for (Loan l : d.loans()) {
                lt.addCell(cell(l.getCreatedAt().toLocalDate().format(DAY), Element.ALIGN_LEFT));
                lt.addCell(num(l.getAmount()));
                lt.addCell(cell(String.valueOf(l.getMonths()), Element.ALIGN_RIGHT));
                lt.addCell(cell(l.getPurpose(), Element.ALIGN_LEFT));
                lt.addCell(cell(l.getStatus().name().charAt(0) + l.getStatus().name().substring(1).toLowerCase(), Element.ALIGN_LEFT));
            }
            doc.add(lt);
        }
        Paragraph g = new Paragraph("Currently guaranteeing for other members: " + money(d.guaranteedForOthers()), N);
        g.setSpacingBefore(6);
        doc.add(g);

        Paragraph note = new Paragraph("This statement was generated electronically and is valid without a signature. "
                + "To check it is genuine, scan the QR code or open " + d.verifyUrl()
                + ". The page shows the figures we issued under this statement number and can confirm that this file has not been changed.", S);
        note.setSpacingBefore(14);
        doc.add(note);

        doc.close();
        return out.toByteArray();
    }

    // ---------- pieces ----------

    /** Draws the QR code as vector squares, so it stays sharp and needs no image library. */
    private static Image qr(PdfWriter writer, String text, float size) {
        try {
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.MARGIN, 0, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
            float cellSize = size / m.getWidth();
            PdfTemplate t = writer.getDirectContent().createTemplate(size, size);
            t.setColorFill(Color.BLACK);
            for (int y = 0; y < m.getHeight(); y++)
                for (int x = 0; x < m.getWidth(); x++)
                    if (m.get(x, y)) t.rectangle(x * cellSize, size - (y + 1) * cellSize, cellSize, cellSize);
            t.fill();
            return Image.getInstance(t);
        } catch (WriterException | BadElementException e) {
            throw new IllegalStateException("Could not draw the QR code", e);
        }
    }

    private static final class Footer extends PdfPageEventHelper {
        private final Data d;
        Footer(Data d) { this.d = d; }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase(d.orgName() + "  ·  Statement " + d.code() + "  ·  " + d.memberNo(), S), 36, 30, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase("Page " + writer.getPageNumber(), S), document.getPageSize().getWidth() - 36, 30, 0);
        }
    }

    private static Paragraph heading(String s) {
        Paragraph p = new Paragraph(s, H2);
        p.setSpacingBefore(12);
        p.setSpacingAfter(5);
        return p;
    }

    private static Paragraph line(String k, String v) {
        Paragraph p = new Paragraph();
        p.add(new Chunk(k + ": ", S));
        p.add(new Chunk(v, N));
        p.setLeading(12);
        return p;
    }

    private static Paragraph spacer(float h) {
        Paragraph p = new Paragraph(" ", N);
        p.setLeading(h);
        return p;
    }

    private static PdfPTable table(float[] widths) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        return t;
    }

    private static PdfPCell th(String s) {
        PdfPCell c = new PdfPCell(new Phrase(s, TH));
        c.setBackgroundColor(GREEN);
        c.setPadding(4);
        c.setBorderColor(GREEN);
        return c;
    }

    private static PdfPCell cell(String s, int align) {
        PdfPCell c = new PdfPCell(new Phrase(s, N));
        c.setPadding(3.5f);
        c.setHorizontalAlignment(align);
        c.setBorderColor(new Color(0xdd, 0xdd, 0xdd));
        return c;
    }

    private static PdfPCell num(BigDecimal v) {
        return cell(money(v), Element.ALIGN_RIGHT);
    }

    static String money(BigDecimal v) {
        return "KES " + new DecimalFormat("#,##0.00").format(v == null ? BigDecimal.ZERO : v);
    }

    private static String label(YearMonth ym) {
        return ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + ym.getYear();
    }

    static BigDecimal sum(List<Contribution> list, ContributionType t) {
        return list.stream().filter(c -> c.getType() == t).map(Contribution::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
