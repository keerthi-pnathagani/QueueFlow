package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.Role;
import com.queueflow.domain.User;
import com.queueflow.dto.AuthDtos.*;
import com.queueflow.dto.UserDtos.UserResponse;
import com.queueflow.config.AppProperties;
import com.queueflow.domain.PasswordResetToken;
import com.queueflow.mail.EmailNotifier;
import com.queueflow.repository.PasswordResetTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.queueflow.repository.UserRepository;
import com.queueflow.security.CurrentUser;
import com.queueflow.security.TokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuditService audit;
    private final EmailNotifier mail;
    private final PasswordResetTokenRepository resetTokens;
    private final int resetValidityMinutes;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService,
                       AuditService audit, EmailNotifier mail, PasswordResetTokenRepository resetTokens,
                       AppProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.audit = audit;
        this.mail = mail;
        this.resetTokens = resetTokens;
        this.resetValidityMinutes = props.mail().passwordResetValidityMinutes();
    }

    /** Self-registration is always a CUSTOMER account. Staff/admin accounts are created by an admin. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw Errors.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(UserService.normalizePhone(req.phone()));
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.CUSTOMER);
        user.setLastLoginAt(LocalDateTime.now());
        users.save(user);
        audit.record("CUSTOMER_REGISTERED", "USER", user.getId(), email);
        mail.welcomeCustomer(user);
        return toAuthResponse(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmailIgnoreCase(req.email().trim())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!user.isActive()) {
            throw new DisabledException("Account disabled");
        }
        user.setLastLoginAt(LocalDateTime.now());
        return toAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse me() {
        return UserResponse.from(currentUserEntity());
    }

    @Transactional
    public UserResponse updateProfile(UpdateProfileRequest req) {
        User user = currentUserEntity();
        user.setFullName(req.fullName().trim());
        user.setPhone(UserService.normalizePhone(req.phone()));
        if (req.emailNotifications() != null) {
            user.setEmailNotifications(req.emailNotifications());
        }
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        User user = currentUserEntity();
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw Errors.badRequest("WRONG_PASSWORD", "Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        audit.record("PASSWORD_CHANGED", "USER", user.getId(), null);
        mail.passwordChanged(user);
    }

    /**
     * Emails a one-time reset link. Behaves the same whether or not the email exists, so the endpoint cannot be
     * used to discover which emails have accounts.
     */
    @Transactional
    public void forgotPassword(ForgotPasswordRequest req) {
        users.findByEmailIgnoreCase(req.email().trim())
                .filter(User::isActive)
                .filter(User::hasDeliverableEmail)
                .ifPresentOrElse(user -> {
                    resetTokens.invalidateAll(user.getId(), LocalDateTime.now());
                    byte[] bytes = new byte[32];
                    RANDOM.nextBytes(bytes);
                    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                    resetTokens.save(new PasswordResetToken(user, sha256(raw),
                            LocalDateTime.now().plusMinutes(resetValidityMinutes)));
                    audit.record("PASSWORD_RESET_REQUESTED", "USER", user.getId(), user.getEmail());
                    mail.passwordResetLink(user, raw, resetValidityMinutes);
                }, () -> log.info("Password reset requested for an unknown or inactive email"));
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        PasswordResetToken token = resetTokens.findByTokenHash(sha256(req.token().trim()))
                .filter(PasswordResetToken::isUsable)
                .orElseThrow(() -> Errors.badRequest("INVALID_RESET_TOKEN",
                        "This reset link is invalid or has expired. Please request a new one."));
        User user = token.getUser();
        if (!user.isActive()) {
            throw Errors.badRequest("INVALID_RESET_TOKEN", "This account is deactivated.");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        resetTokens.invalidateAll(user.getId(), LocalDateTime.now());
        audit.record("PASSWORD_RESET_COMPLETED", "USER", user.getId(), user.getEmail());
        mail.passwordChanged(user);
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private User currentUserEntity() {
        Long id = CurrentUser.get().id();
        return users.findWithDepartmentById(id).orElseThrow(() -> Errors.notFound("User", id));
    }

    private AuthResponse toAuthResponse(User user) {
        return new AuthResponse(tokenService.issue(user), "Bearer", tokenService.validitySeconds(),
                UserResponse.from(user));
    }
}
