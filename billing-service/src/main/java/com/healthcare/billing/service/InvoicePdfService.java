package com.healthcare.billing.service;

import com.healthcare.billing.entity.Invoice;
import com.healthcare.billing.entity.InvoiceItem;
import com.healthcare.billing.repository.InvoiceItemRepository;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.List;

@Service
public class InvoicePdfService {

    private final InvoiceItemRepository invoiceItemRepository;

    public InvoicePdfService(InvoiceItemRepository invoiceItemRepository) {
        this.invoiceItemRepository = invoiceItemRepository;
    }

    public byte[] generateInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4);
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 20, Font.BOLD);
            Font headerFont = new Font(Font.HELVETICA, 12, Font.BOLD);
            Font normalFont = new Font(Font.HELVETICA, 11);

            Paragraph title = new Paragraph("FACTURE MEDICALE", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Numero : " + invoice.getInvoiceNumber(), normalFont));
            document.add(new Paragraph("Patient ID : " + invoice.getPatientId(), normalFont));
            document.add(new Paragraph("Consultation ID : " + invoice.getConsultationId(), normalFont));
            document.add(new Paragraph("Date d'emission : " + invoice.getIssueDate(), normalFont));
            document.add(new Paragraph("Date d'echeance : " + invoice.getDueDate(), normalFont));
            document.add(new Paragraph("Statut : " + invoice.getStatus(), normalFont));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(4);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{4, 1, 2, 2});

            addHeader(table, "Description", headerFont);
            addHeader(table, "Qte", headerFont);
            addHeader(table, "Prix unitaire", headerFont);
            addHeader(table, "Total ligne", headerFont);

            List<InvoiceItem> items = invoiceItemRepository.findAll()
                    .stream()
                    .filter(i -> i.getInvoice() != null
                            && i.getInvoice().getId() != null
                            && i.getInvoice().getId().equals(invoice.getId()))
                    .toList();

            for (InvoiceItem item : items) {
                table.addCell(new PdfPCell(new Paragraph(item.getDescription(), normalFont)));
                table.addCell(new PdfPCell(new Paragraph(String.valueOf(item.getQuantity()), normalFont)));
                table.addCell(new PdfPCell(new Paragraph(String.valueOf(item.getUnitPrice()), normalFont)));
                table.addCell(new PdfPCell(new Paragraph(String.valueOf(item.getLineTotal()), normalFont)));
            }

            document.add(table);
            document.add(new Paragraph(" "));

            Paragraph total = new Paragraph("TOTAL A PAYER : " + invoice.getTotalAmount(), headerFont);
            total.setAlignment(Element.ALIGN_RIGHT);
            document.add(total);

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Erreur generation PDF", e);
        }
    }

    private void addHeader(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Paragraph(text, font));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(cell);
    }
}