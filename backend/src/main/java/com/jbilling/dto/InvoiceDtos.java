package com.jbilling.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class InvoiceDtos {
    private InvoiceDtos() {
    }

    public record CustomerInput(
            Long id,
            @NotBlank(message = "Customer name is required") String name,
            String mobile,
            String address,
            String gstin) {
    }

    public record ItemInput(
            String description,
            String metal,
            String purity,
            String hsn,
            String huid,
            Integer pieces,
            BigDecimal grossWeight,
            BigDecimal stoneWeight,
            BigDecimal netWeight,
            BigDecimal rate,
            String makingType,
            BigDecimal makingValue,
            BigDecimal stoneCharges,
            BigDecimal hallmarkCharges,
            Long stockItemId,
            Long stockUnitId,
            String serialNumber) {
    }

    public record ExchangeInput(
            String description,
            String metal,
            String purity,
            BigDecimal weight,
            BigDecimal deductionPercent,
            BigDecimal rate) {
    }

    public record InvoiceRequest(
            @Valid CustomerInput customer,
            LocalDate invoiceDate,
            @NotEmpty(message = "Add at least one item") List<ItemInput> items,
            List<ExchangeInput> exchangeItems,
            BigDecimal discount,
            String gstType,
            String paymentMode,
            BigDecimal amountPaid,
            String notes,
            String ownerSignature) {
    }

    public record PaymentRequest(BigDecimal amount, String mode) {
    }

    public record SignatureRequest(String signature, String type, Boolean saveAsDefault) {
    }
}
