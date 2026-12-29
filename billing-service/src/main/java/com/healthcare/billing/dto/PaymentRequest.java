package com.healthcare.billing.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.healthcare.billing.entity.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
public record PaymentRequest(@NotNull @Valid InvoiceRef invoice,
    @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal amount,
    @NotNull PaymentMethod method,@NotNull PaymentStatus status,LocalDate paymentDate,
    @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{1,80}") String transactionReference) {
    public record InvoiceRef(@NotNull @Positive Long id) {}
}
