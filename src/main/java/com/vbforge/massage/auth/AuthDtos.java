package com.vbforge.massage.auth;

import com.vbforge.massage.user.Role;
import jakarta.validation.constraints.*;
import com.vbforge.massage.common.Patterns;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 190) String email,
            @Size(max = 30) @Pattern(regexp = Patterns.PHONE, message = "Enter a valid phone number") String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull Role role,
            @Size(max = 120) String salonName,
            @Size(max = 80) String city) {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record RegisteredUser(Long id, String email, Role role) {}

    public record TokenResponse(String tokenType, String accessToken, String refreshToken, long expiresIn, Role role) {}

    /** Internal pair of tokens produced by login/refresh. */
    public record AuthTokens(String accessToken, String refreshToken, long expiresIn, Role role) {
        public TokenResponse toResponse() {
            return new TokenResponse("Bearer", accessToken, refreshToken, expiresIn, role);
        }
    }
}