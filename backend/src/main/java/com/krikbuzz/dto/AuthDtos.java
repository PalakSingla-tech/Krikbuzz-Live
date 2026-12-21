package com.krikbuzz.dto;

import com.krikbuzz.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record SignupRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotBlank @Size(max = 100) String name
    ) {
        public SignupRequest {
            email = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
            name = name != null ? name.trim() : null;
        }
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {
        public LoginRequest {
            email = email != null ? email.trim().toLowerCase(Locale.ROOT) : null;
        }
    }

    public record UserDto(UUID id, String email, String name, String role) {
        public static UserDto from(User u) {
            Objects.requireNonNull(u, "User must not be null");
            return new UserDto(u.getId(), u.getEmail(), u.getName(), u.getRole());
        }
    }

    public record AuthResponse(String token, UserDto user) {}
}