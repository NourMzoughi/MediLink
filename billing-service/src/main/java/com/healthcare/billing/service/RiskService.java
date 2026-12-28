package com.healthcare.billing.service;

import com.healthcare.billing.entity.Invoice;
import com.healthcare.billing.entity.InvoiceStatus;
import com.healthcare.billing.entity.Payment;
import com.healthcare.billing.entity.PaymentStatus;
import com.healthcare.billing.repository.InvoiceRepository;
import com.healthcare.billing.repository.PaymentRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RiskService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;

    public RiskService(InvoiceRepository invoiceRepository, PaymentRepository paymentRepository) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
    }

    public Map<String, Object> assessRisk(Invoice invoice) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        // 1. Retard (max 50 points)
        if (invoice.getDueDate() != null && invoice.getStatus() != InvoiceStatus.PAID) {
            long daysLate = ChronoUnit.DAYS.between(invoice.getDueDate(), LocalDate.now());
            if (daysLate > 0) {
                int points = (int) Math.min(50, daysLate * 2);
                score += points;
                reasons.add(daysLate + " jours de retard (+" + points + ")");
            }
        }

        // 2. Statut (max 20 points)
        if (invoice.getStatus() == InvoiceStatus.OVERDUE) {
            score += 20;
            reasons.add("Statut OVERDUE (+20)");
        } else if (invoice.getStatus() == InvoiceStatus.PENDING) {
            score += 10;
            reasons.add("Statut PENDING (+10)");
        }

        // 3. Montant élevé (max 15 points)
        BigDecimal total = invoice.getTotalAmount();
        if (total != null) {
            if (total.compareTo(new BigDecimal("1000")) > 0) {
                score += 15;
                reasons.add("Montant > 1000 TND (+15)");
            } else if (total.compareTo(new BigDecimal("500")) > 0) {
                score += 8;
                reasons.add("Montant > 500 TND (+8)");
            }
        }

        // 4. Historique du patient (max 15 points)
        long previousPaid = invoiceRepository.findAll().stream()
                .filter(i -> i.getPatientId() != null
                        && i.getPatientId().equals(invoice.getPatientId())
                        && i.getId() != null
                        && !i.getId().equals(invoice.getId())
                        && i.getStatus() == InvoiceStatus.PAID)
                .count();
        long previousUnpaid = invoiceRepository.findAll().stream()
                .filter(i -> i.getPatientId() != null
                        && i.getPatientId().equals(invoice.getPatientId())
                        && i.getId() != null
                        && !i.getId().equals(invoice.getId())
                        && (i.getStatus() == InvoiceStatus.OVERDUE || i.getStatus() == InvoiceStatus.PENDING))
                .count();

        if (previousUnpaid > previousPaid) {
            score += 15;
            reasons.add("Patient avec historique de non-paiement (+15)");
        } else if (previousPaid > 0 && previousUnpaid == 0) {
            reasons.add("Patient avec bon historique de paiement (0)");
        }

        score = Math.min(100, score);

        String level;
        if (score >= 70) level = "HIGH";
        else if (score >= 40) level = "MEDIUM";
        else level = "LOW";

        Map<String, Object> result = new HashMap<>();
        result.put("invoiceId", invoice.getId());
        result.put("invoiceNumber", invoice.getInvoiceNumber());
        result.put("score", score);
        result.put("level", level);
        result.put("reasons", reasons);
        return result;
    }

    public List<Map<String, Object>> assessAllRisks() {
        List<Map<String, Object>> results = new ArrayList<>();
        for (Invoice invoice : invoiceRepository.findAll()) {
            if (invoice.getStatus() != InvoiceStatus.PAID
                    && invoice.getStatus() != InvoiceStatus.CANCELLED) {
                results.add(assessRisk(invoice));
            }
        }
        return results;
    }
}