package com.healthcare.billing.service;
import com.healthcare.billing.config.BillingIdentity;
import com.healthcare.billing.dto.InvoiceRequest;
import com.healthcare.billing.entity.*;
import com.healthcare.billing.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.List;
import static com.healthcare.billing.service.BillingRules.*;

@Service
@Transactional
public class InvoiceService {
    private final InvoiceRepository invoices;
    private final InvoiceItemRepository items;
    private final PaymentRepository payments;
    private final BillingIdentity identity;
    private final References references;
    public InvoiceService(InvoiceRepository invoices,InvoiceItemRepository items,PaymentRepository payments,
                          BillingIdentity identity,References references) {
        this.invoices=invoices;this.items=items;this.payments=payments;this.identity=identity;this.references=references;
    }
    public List<Invoice> getAllInvoices() {
        var profile=identity.current();
        return profile.role().equals("ADMIN") ? invoices.findAll() : invoices.findByPatientId(profile.id());
    }
    public Invoice getInvoiceById(Long id) {
        var invoice=invoices.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        var profile=identity.current();
        if (!profile.role().equals("ADMIN") && !invoice.getPatientId().equals(profile.id())) throw BillingIdentity.forbidden();
        return invoice;
    }
    public record LineView(Long id,String description,Integer quantity,BigDecimal unitPrice,BigDecimal lineTotal) {}
    public List<LineView> getItems(Long id) {
        getInvoiceById(id);
        return items.findByInvoiceId(id).stream().map(i->new LineView(i.getId(),i.getDescription(),i.getQuantity(),i.getUnitPrice(),i.getLineTotal())).toList();
    }
    public Invoice createInvoice(InvoiceRequest request) {
        conflict(!invoices.existsByInvoiceNumber(request.invoiceNumber()),"Numéro de facture déjà utilisé");
        return save(new Invoice(),request);
    }
    public Invoice updateInvoice(Long id, InvoiceRequest request) {
        Invoice invoice=lock(id);
        conflict(!payments.existsByInvoiceId(id),"Facture avec paiements non modifiable");
        conflict(invoice.getInvoiceNumber().equals(request.invoiceNumber()) || !invoices.existsByInvoiceNumber(request.invoiceNumber()),"Numéro de facture déjà utilisé");
        return save(invoice,request);
    }
    private Invoice save(Invoice invoice,InvoiceRequest request) {
        require(request.status()!=InvoiceStatus.PAID,"Le statut payé est calculé");
        require(!request.dueDate().isBefore(request.issueDate()),"Date d'échéance invalide");
        references.validate(request.patientId(),request.consultationId());
        var lines=request.items()==null ? List.<InvoiceRequest.Line>of() : request.items();
        if (!lines.isEmpty()) {
            BigDecimal total=lines.stream().map(l->l.unitPrice().multiply(BigDecimal.valueOf(l.quantity()))).reduce(BigDecimal.ZERO,BigDecimal::add);
            require(total.compareTo(request.totalAmount())==0,"Total différent des lignes");
        } else if (invoice.getId()!=null && request.items()==null) {
            var existing=items.findByInvoiceId(invoice.getId());
            require(existing.isEmpty() || existing.stream().map(InvoiceItem::getLineTotal).reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(request.totalAmount())==0,"Total différent des lignes");
        }
        invoice.setInvoiceNumber(request.invoiceNumber());invoice.setPatientId(request.patientId());invoice.setConsultationId(request.consultationId());
        invoice.setTotalAmount(request.totalAmount());invoice.setStatus(request.status());invoice.setIssueDate(request.issueDate());invoice.setDueDate(request.dueDate());
        invoice=invoices.save(invoice);
        if (request.items()!=null) {
            items.deleteByInvoiceId(invoice.getId());
            for (var line:lines) {
                InvoiceItem item=new InvoiceItem();item.setInvoice(invoice);item.setDescription(line.description());item.setQuantity(line.quantity());item.setUnitPrice(line.unitPrice());items.save(item);
            }
        }
        return invoice;
    }
    Invoice lock(Long id) { return invoices.lock(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    public void deleteInvoice(Long id) {
        lock(id);conflict(!payments.existsByInvoiceId(id),"Facture avec paiements non supprimable");items.deleteByInvoiceId(id);invoices.deleteById(id);
    }
}
