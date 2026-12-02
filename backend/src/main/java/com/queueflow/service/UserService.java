package com.queueflow.service;

import com.queueflow.common.PageResponse;
import com.queueflow.common.exception.Errors;
import com.queueflow.domain.Department;
import com.queueflow.domain.Role;
import com.queueflow.domain.User;
import com.queueflow.dto.JourneyDtos.NewCustomer;
import com.queueflow.dto.UserDtos.*;
import com.queueflow.mail.EmailNotifier;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.UserRepository;
import com.queueflow.security.CurrentUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final EmailNotifier mail;

    public UserService(UserRepository users, DepartmentRepository departments, PasswordEncoder passwordEncoder,
                       AuditService audit, EmailNotifier mail) {
        this.users = users;
        this.departments = departments;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.mail = mail;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(Role role, Boolean active, String q, int page, int size) {
        return PageResponse.of(users.search(role, active, AuditService.blankToNull(q),
                PageRequest.of(page, Math.min(size, 200), Sort.by("fullName"))), UserResponse::from);
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw Errors.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(normalizePhone(req.phone()));
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        user.setDepartment(resolveDepartment(req.role(), req.departmentId()));
        users.save(user);
        audit.record("USER_CREATED", "USER", user.getId(), req.role() + " " + email);
        mail.accountCreatedByAdmin(user);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest req) {
        User user = find(id);
        if (user.getId().equals(CurrentUser.get().id()) && req.role() != user.getRole()) {
            throw Errors.conflict("SELF_ROLE_CHANGE", "You cannot change your own role");
        }
        user.setFullName(req.fullName().trim());
        user.setPhone(normalizePhone(req.phone()));
        user.setRole(req.role());
        user.setDepartment(resolveDepartment(req.role(), req.departmentId()));
        audit.record("USER_UPDATED", "USER", id, req.role().name());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse setActive(Long id, boolean active) {
        User user = find(id);
        if (!active && user.getId().equals(CurrentUser.get().id())) {
            throw Errors.conflict("SELF_DEACTIVATION", "You cannot deactivate your own account");
        }
        user.setActive(active);
        audit.record(active ? "USER_ACTIVATED" : "USER_DEACTIVATED", "USER", id, user.getEmail());
        return UserResponse.from(user);
    }

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest req) {
        User user = find(id);
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        audit.record("PASSWORD_RESET", "USER", id, user.getEmail());
        mail.passwordResetByAdmin(user);
    }

    @Transactional(readOnly = true)
    public List<CustomerLookup> searchCustomers(String q) {
        if (q == null || q.trim().length() < 2) {
            return List.of();
        }
        return users.searchCustomers(q.trim(), PageRequest.of(0, 20)).stream().map(CustomerLookup::from).toList();
    }

    /** Creates a lightweight customer account for a walk-in visitor who has no online account. */
    @Transactional
    public User createWalkInCustomer(NewCustomer nc) {
        String email = nc.email() != null && !nc.email().isBlank()
                ? nc.email().trim().toLowerCase()
                : "walkin-" + UUID.randomUUID().toString().substring(0, 8) + "@walkin.queueflow.local";
        if (users.existsByEmailIgnoreCase(email)) {
            throw Errors.conflict("EMAIL_TAKEN",
                    "A customer with this email already exists — search and select the existing customer instead");
        }
        User user = new User();
        user.setFullName(nc.fullName().trim());
        user.setEmail(email);
        user.setPhone(normalizePhone(nc.phone()));
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setRole(Role.CUSTOMER);
        users.save(user);
        audit.record("WALKIN_CUSTOMER_CREATED", "USER", user.getId(), user.getFullName());
        return user;
    }

    private Department resolveDepartment(Role role, Long departmentId) {
        if (role != Role.STAFF) {
            return null;
        }
        if (departmentId == null) {
            throw Errors.badRequest("DEPARTMENT_REQUIRED", "Staff members must belong to a department");
        }
        return departments.findById(departmentId).orElseThrow(() -> Errors.notFound("Department", departmentId));
    }

    private User find(Long id) {
        return users.findWithDepartmentById(id).orElseThrow(() -> Errors.notFound("User", id));
    }

    static String normalizePhone(String phone) {
        return phone == null || phone.isBlank() ? null : phone.trim();
    }
}
