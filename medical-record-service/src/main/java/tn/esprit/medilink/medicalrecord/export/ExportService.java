package tn.esprit.medilink.medicalrecord.export;

import tn.esprit.medilink.medicalrecord.dto.*;
import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.List;

/** PDF (OpenPDF) and Excel (Apache POI) exports of the medical records. */
@Service
public class ExportService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Color PRIMARY = new Color(13, 110, 253);
    private static final String[] RECORD_HEADERS =
            {"ID", "Patient ID", "Status", "Created at", "Updated at", "Histories", "Documents", "Notes"};

    // ------------------------------------------------------------------ PDF: list of records

    public byte[] recordsToPdf(List<MedicalRecordResponse> records, String filterDescription) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 30, 30, 30, 30);
        PdfWriter.getInstance(doc, out);
        doc.open();
        addTitle(doc, "MediLink - Medical records", filterDescription, records.size() + " record(s)");

        PdfPTable table = new PdfPTable(RECORD_HEADERS.length);
        table.setWidthPercentage(100);
        for (String h : RECORD_HEADERS) table.addCell(headerCell(h));
        boolean odd = false;
        for (MedicalRecordResponse r : records) {
            Color bg = odd ? new Color(242, 246, 252) : Color.WHITE;
            table.addCell(cell(String.valueOf(r.id()), bg));
            table.addCell(cell(String.valueOf(r.patientId()), bg));
            table.addCell(cell(r.status().name(), bg));
            table.addCell(cell(fmt(r.createdAt(), DATE_TIME), bg));
            table.addCell(cell(fmt(r.updatedAt(), DATE_TIME), bg));
            table.addCell(cell(String.valueOf(r.historyCount()), bg));
            table.addCell(cell(String.valueOf(r.documentCount()), bg));
            table.addCell(cell(String.valueOf(r.noteCount()), bg));
            odd = !odd;
        }
        doc.add(table);
        addFooter(doc);
        doc.close();
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ PDF: one full record

    public byte[] recordDetailsToPdf(MedicalRecordDetailsResponse r) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(doc, out);
        doc.open();
        String patient = r.patient() == null ? "#" + r.patientId() : r.patient().fullName() + " (#" + r.patientId() + ")";
        addTitle(doc, "Medical record #" + r.id(), "Patient: " + patient,
                "Status: " + r.status() + "   |   Created: " + fmt(r.createdAt(), DATE_TIME)
                        + "   |   Updated: " + fmt(r.updatedAt(), DATE_TIME));

        section(doc, "Medical history (" + r.histories().size() + ")");
        PdfPTable h = table(new float[]{3, 2, 6}, "Condition", "Diagnosed at", "Description");
        r.histories().forEach(x -> {
            h.addCell(cell(x.conditionName(), Color.WHITE));
            h.addCell(cell(fmt(x.diagnosedAt(), DATE), Color.WHITE));
            h.addCell(cell(nz(x.description()), Color.WHITE));
        });
        doc.add(h);

        section(doc, "Documents (" + r.documents().size() + ")");
        PdfPTable d = table(new float[]{4, 2, 2, 1}, "File name", "Type", "Uploaded at", "File");
        r.documents().forEach(x -> {
            d.addCell(cell(x.fileName(), Color.WHITE));
            d.addCell(cell(x.documentType().name(), Color.WHITE));
            d.addCell(cell(fmt(x.uploadedAt(), DATE_TIME), Color.WHITE));
            d.addCell(cell(x.hasFile() ? "Yes" : "No", Color.WHITE));
        });
        doc.add(d);

        section(doc, "Medical notes (" + r.notes().size() + ")");
        PdfPTable n = table(new float[]{2, 1.3f, 1.5f, 6}, "Date", "Doctor", "Consultation", "Content");
        r.notes().forEach(x -> {
            n.addCell(cell(fmt(x.createdAt(), DATE_TIME), Color.WHITE));
            n.addCell(cell("#" + x.doctorId(), Color.WHITE));
            n.addCell(cell(x.consultationId() == null ? "-" : "#" + x.consultationId(), Color.WHITE));
            n.addCell(cell(x.content(), Color.WHITE));
        });
        doc.add(n);
        addFooter(doc);
        doc.close();
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ Excel

    public byte[] recordsToExcel(List<MedicalRecordResponse> records) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Medical records");

            CellStyle header = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setAlignment(HorizontalAlignment.CENTER);

            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd hh:mm"));

            Row head = sheet.createRow(0);
            for (int i = 0; i < RECORD_HEADERS.length; i++) {
                Cell c = head.createCell(i);
                c.setCellValue(RECORD_HEADERS[i]);
                c.setCellStyle(header);
            }
            int rowIdx = 1;
            for (MedicalRecordResponse r : records) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(r.id());
                row.createCell(1).setCellValue(r.patientId());
                row.createCell(2).setCellValue(r.status().name());
                dateCell(row, 3, r.createdAt(), dateStyle);
                dateCell(row, 4, r.updatedAt(), dateStyle);
                row.createCell(5).setCellValue(r.historyCount());
                row.createCell(6).setCellValue(r.documentCount());
                row.createCell(7).setCellValue(r.noteCount());
            }
            sheet.setAutoFilter(new CellRangeAddress(0, Math.max(rowIdx - 1, 0), 0, RECORD_HEADERS.length - 1));
            sheet.createFreezePane(0, 1);
            for (int i = 0; i < RECORD_HEADERS.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Excel export failed", e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void dateCell(Row row, int idx, LocalDateTime value, CellStyle style) {
        Cell c = row.createCell(idx);
        if (value != null) {
            c.setCellValue(value);
            c.setCellStyle(style);
        }
    }

    private static void addTitle(Document doc, String title, String subtitle, String info) {
        Paragraph t = new Paragraph(title, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, PRIMARY));
        t.setSpacingAfter(4);
        doc.add(t);
        if (subtitle != null && !subtitle.isBlank()) {
            doc.add(new Paragraph(subtitle, FontFactory.getFont(FontFactory.HELVETICA, 11, Color.DARK_GRAY)));
        }
        Paragraph i = new Paragraph(info, FontFactory.getFont(FontFactory.HELVETICA, 10, Color.GRAY));
        i.setSpacingAfter(12);
        doc.add(i);
    }

    private static void section(Document doc, String title) {
        Paragraph p = new Paragraph(title, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, PRIMARY));
        p.setSpacingBefore(14);
        p.setSpacingAfter(6);
        doc.add(p);
    }

    private static void addFooter(Document doc) {
        Paragraph f = new Paragraph("Generated on " + LocalDateTime.now().format(DATE_TIME)
                + " - fictitious data for an educational project",
                FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, Color.GRAY));
        f.setSpacingBefore(12);
        doc.add(f);
    }

    private static PdfPTable table(float[] widths, String... headers) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        for (String h : headers) t.addCell(headerCell(h));
        return t;
    }

    private static PdfPCell headerCell(String text) {
        PdfPCell c = new PdfPCell(new Phrase(text, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE)));
        c.setBackgroundColor(PRIMARY);
        c.setPadding(6);
        return c;
    }

    private static PdfPCell cell(String text, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(nz(text), FontFactory.getFont(FontFactory.HELVETICA, 9)));
        c.setBackgroundColor(bg);
        c.setPadding(5);
        return c;
    }

    private static String fmt(TemporalAccessor value, DateTimeFormatter f) {
        return value == null ? "-" : f.format(value);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
