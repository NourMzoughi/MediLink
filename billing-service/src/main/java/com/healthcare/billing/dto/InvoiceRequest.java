package com.healthcare.billing.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.healthcare.billing.entity.InvoiceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
public record InvoiceRequest(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{1,64}") String invoiceNumber,
    @NotNull @Positive Long patientId, @Positive Long consultationId,
    @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal totalAmount,
    @NotNull InvoiceStatus status, @NotNull LocalDate issueDate, @NotNull LocalDate dueDate,
    @Size(max=100) List<@Valid Line> items) {
    public record Line(@NotBlank @Size(max=200) String description,@NotNull @Positive @Max(100000) Integer quantity,
        @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal unitPrice) {}
}
