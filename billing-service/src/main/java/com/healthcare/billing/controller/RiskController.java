package com.healthcare.billing.controller;

import com.healthcare.billing.entity.Invoice;
import com.healthcare.billing.service.InvoiceService;
import com.healthcare.billing.service.RiskService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/risk")
@CrossOrigin(origins = "http://localhost:5173")
public class RiskController {

    private final RiskService riskService;
    private final InvoiceService invoiceService;

    public RiskController(RiskService riskService, InvoiceService invoiceService) {
        this.riskService = riskService;
        this.invoiceService = invoiceService;
    }

    @GetMapping("/invoices/{id}")
    public Map<String, Object> riskForInvoice(@PathVariable Long id) {
        Invoice invoice = invoiceService.getInvoiceById(id);
        return riskService.assessRisk(invoice);
    }

    @GetMapping("/at-risk")
    public List<Map<String, Object>> allAtRisk() {
        return riskService.assessAllRisks();
    }
}