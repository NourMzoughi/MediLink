
package com.healthcare.billing.service;

import com.healthcare.billing.entity.Invoice;
import com.healthcare.billing.repository.InvoiceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;

    public InvoiceService(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    public List<Invoice> getAllInvoices() {
        return invoiceRepository.findAll();
    }

    public Invoice getInvoiceById(Long id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Invoice not found"));
    }

    public Invoice createInvoice(Invoice invoice) {
        return invoiceRepository.save(invoice);
    }

    public Invoice updateInvoice(Long id, Invoice updatedInvoice) {
        Invoice invoice = getInvoiceById(id);

        invoice.setInvoiceNumber(updatedInvoice.getInvoiceNumber());
        invoice.setPatientId(updatedInvoice.getPatientId());
        invoice.setConsultationId(updatedInvoice.getConsultationId());
        invoice.setTotalAmount(updatedInvoice.getTotalAmount());
        invoice.setStatus(updatedInvoice.getStatus());
        invoice.setIssueDate(updatedInvoice.getIssueDate());
        invoice.setDueDate(updatedInvoice.getDueDate());

        return invoiceRepository.save(invoice);
    }

    public void deleteInvoice(Long id) {
        invoiceRepository.deleteById(id);
    }
}
