
package com.healthcare.billing.repository;

import com.healthcare.billing.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    java.util.List<Payment> findByInvoiceId(Long id);
    boolean existsByTransactionReference(String reference);
    boolean existsByInvoiceId(Long id);
    @org.springframework.data.jpa.repository.Query("select p.invoice.id from Payment p where p.id=:id")
    java.util.Optional<Long> findInvoiceId(@org.springframework.data.repository.query.Param("id") Long id);
}
