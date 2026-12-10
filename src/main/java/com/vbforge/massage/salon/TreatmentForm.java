package com.vbforge.massage.salon;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record TreatmentForm(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        @NotNull @Min(15) @Max(480) Integer durationMinutes,
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price) {

    public static TreatmentForm empty() {
        return new TreatmentForm("", "", 60, null);
    }

    public static TreatmentForm from(Treatment t) {
        return new TreatmentForm(t.getName(), t.getDescription(), t.getDurationMinutes(), t.getPrice());
    }
}