package com.vbforge.massage.salon;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import com.vbforge.massage.common.Patterns;

public record SalonForm(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 80) String city,
        @Size(max = 30) @Pattern(regexp = Patterns.PHONE, message = "Enter a valid phone number") String phone,
        @Size(max = 2000) String description) {

    public static SalonForm empty() {
        return new SalonForm("", "", "", "");
    }

    public static SalonForm from(Salon s) {
        return new SalonForm(s.getName(), s.getCity(), s.getPhone(), s.getDescription());
    }
}