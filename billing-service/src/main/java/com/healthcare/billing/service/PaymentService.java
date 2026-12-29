package com.healthcare.billing.service;
import com.healthcare.billing.dto.PaymentRequest;
import com.healthcare.billing.entity.*;
import com.healthcare.billing.repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static com.healthcare.billing.service.BillingRules.*;

@Service
@Transactional
public class PaymentService {
    private final PaymentRepository payments;
    private final InvoiceService invoices;
    public PaymentService(PaymentRepository payments,InvoiceService invoices) {this.payments=payments;this.invoices=invoices;}
    public List<Payment> getAllPayments(){return payments.findAll();}
    public Payment getPaymentById(Long id){return payments.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
    public Payment createPayment(PaymentRequest request){
        Invoice invoice=invoices.lock(request.invoice().id());
        conflict(!payments.existsByTransactionReference(request.transactionReference()),"Référence de paiement déjà utilisée");
        return save(new Payment(),invoice,request);
    }
    public Payment updatePayment(Long id,PaymentRequest request){
        Invoice invoice=invoices.lock(payments.findInvoiceId(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)));
        Payment payment=getPaymentById(id);
        conflict(payment.getStatus()==PaymentStatus.PENDING,"Paiement final non modifiable");
        conflict(invoice.getId().equals(request.invoice().id()),"Facture non modifiable");
        conflict(payment.getTransactionReference().equals(request.transactionReference()) || !payments.existsByTransactionReference(request.transactionReference()),"Référence déjà utilisée");
        return save(payment,invoice,request);
    }
    private Payment save(Payment payment,Invoice invoice,PaymentRequest r){
        conflict(invoice.getStatus()==InvoiceStatus.PENDING || invoice.getStatus()==InvoiceStatus.OVERDUE,"Facture non payable");
        require(r.status()!=PaymentStatus.REFUNDED,"Remboursement non défini");
        BigDecimal paid=payments.findByInvoiceId(invoice.getId()).stream().filter(p->p.getStatus()==PaymentStatus.COMPLETED)
             .map(Payment::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
        require(paid.add(r.amount()).compareTo(invoice.getTotalAmount())<=0,"Montant supérieur au solde");
        require(r.paymentDate()==null || !r.paymentDate().isAfter(LocalDate.now()),"Date de paiement future");
        payment.setInvoice(invoice);payment.setAmount(r.amount());payment.setMethod(r.method());payment.setStatus(r.status());
        payment.setPaymentDate(r.paymentDate()==null ? LocalDate.now():r.paymentDate());payment.setTransactionReference(r.transactionReference());
        if(r.status()==PaymentStatus.COMPLETED && paid.add(r.amount()).compareTo(invoice.getTotalAmount())==0)invoice.setStatus(InvoiceStatus.PAID);
        return payments.save(payment);
    }
    public void deletePayment(Long id){
        invoices.lock(payments.findInvoiceId(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)));
        Payment payment=getPaymentById(id);
        conflict(payment.getStatus()==PaymentStatus.PENDING || payment.getStatus()==PaymentStatus.FAILED,"Paiement comptabilisé non supprimable");
        payments.delete(payment);
    }
}
