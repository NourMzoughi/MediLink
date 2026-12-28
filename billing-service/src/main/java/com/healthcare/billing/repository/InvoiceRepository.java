
package com.healthcare.billing.repository;

import com.healthcare.billing.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    java.util.List<Invoice> findByPatientId(Long patientId);
    boolean existsByInvoiceNumber(String number);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select i from Invoice i where i.id = :id")
    java.util.Optional<Invoice> lock(@org.springframework.data.repository.query.Param("id") Long id);

}
