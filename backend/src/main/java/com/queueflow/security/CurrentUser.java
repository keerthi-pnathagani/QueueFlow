package com.queueflow.security;

import com.queueflow.domain.Role;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Optional;

/** The authenticated principal, read from the JWT of the current request. */
public record CurrentUser(Long id, String name, Role role, Long departmentId) {

    public static CurrentUser get() {
        return find().orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Not authenticated"));
    }

    public static Optional<CurrentUser> find() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return Optional.empty();
        }
        return Optional.of(fromJwt(jwt));
    }

    public static CurrentUser fromJwt(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        Role role = roles == null || roles.isEmpty() ? Role.CUSTOMER : Role.valueOf(roles.getFirst());
        Object dept = jwt.getClaims().get("departmentId");
        Long departmentId = dept instanceof Number n ? n.longValue() : null;
        return new CurrentUser(Long.valueOf(jwt.getSubject()), jwt.getClaimAsString("name"), role, departmentId);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isStaff() {
        return role == Role.STAFF;
    }

    public boolean isCustomer() {
        return role == Role.CUSTOMER;
    }
}
