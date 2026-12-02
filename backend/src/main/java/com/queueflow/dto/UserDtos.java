package com.queueflow.dto;

import com.queueflow.domain.Role;
import com.queueflow.domain.User;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

import static com.queueflow.dto.AuthDtos.PHONE_REGEX;

public final class UserDtos {

    private UserDtos() {
    }

    public record UserResponse(Long id, String fullName, String email, String phone, Role role,
                               Long departmentId, String departmentName, boolean active,
                               boolean emailNotifications, LocalDateTime lastLoginAt, LocalDateTime createdAt) {

        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(),
                    u.getDepartment() != null ? u.getDepartment().getId() : null,
                    u.getDepartment() != null ? u.getDepartment().getName() : null,
                    u.isActive(), u.isEmailNotifications(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    public record CreateUserRequest(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @Pattern(regexp = PHONE_REGEX, message = "must be a valid phone number") String phone,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8-72 characters") String password,
            @NotNull Role role,
            Long departmentId) {
    }

    public record UpdateUserRequest(
            @NotBlank @Size(max = 120) String fullName,
            @Pattern(regexp = PHONE_REGEX, message = "must be a valid phone number") String phone,
            @NotNull Role role,
            Long departmentId) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(min = 8, max = 72, message = "must be 8-72 characters") String newPassword) {
    }

    public record StatusRequest(boolean active) {
    }

    /** Lightweight customer record used by walk-in registration lookups. */
    public record CustomerLookup(Long id, String fullName, String email, String phone) {
        public static CustomerLookup from(User u) {
            return new CustomerLookup(u.getId(), u.getFullName(), u.getEmail(), u.getPhone());
        }
    }
}
