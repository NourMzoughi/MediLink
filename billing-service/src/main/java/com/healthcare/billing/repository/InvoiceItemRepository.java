
package com.healthcare.billing.repository;

import com.healthcare.billing.entity.InvoiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {
    java.util.List<InvoiceItem> findByInvoiceId(Long id);
    void deleteByInvoiceId(Long id);
}
