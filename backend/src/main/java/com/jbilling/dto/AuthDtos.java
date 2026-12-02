package com.jbilling.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank(message = "Owner name is required") String ownerName,
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email") String email,
            @NotBlank(message = "Mobile is required")
            @Pattern(regexp = "^[6-9]\\d{9}$", message = "Enter a valid 10 digit mobile number") String mobile,
            @NotBlank(message = "Password is required")
            @Size(min = 6, message = "Password must be at least 6 characters") String password,
            String shopName) {
    }

    /** identifier = email OR mobile number. */
    public record LoginRequest(
            @NotBlank(message = "Email or mobile is required") String identifier,
            @NotBlank(message = "Password is required") String password) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 6, message = "New password must be at least 6 characters") String newPassword) {
    }

    public record UserView(Long id, String ownerName, String email, String mobile, String shopName) {
    }

    public record AuthResponse(String token, UserView user, boolean profileComplete) {
    }
}
