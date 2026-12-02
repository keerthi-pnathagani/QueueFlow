package com.queueflow.service;

import com.queueflow.common.PageResponse;
import com.queueflow.domain.AuditLog;
import com.queueflow.dto.NotificationDtos.AuditLogResponse;
import com.queueflow.repository.AuditLogRepository;
import com.queueflow.security.CurrentUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/** Records who did what. Joins the caller's transaction so the audit row commits atomically with the change. */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(String action, String entityType, Long entityId, String details) {
        CurrentUser actor = CurrentUser.find().orElse(null);
        repository.save(new AuditLog(actor != null ? actor.id() : null, actor != null ? actor.name() : "system",
                action, entityType, entityId, details));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(String entityType, String q, LocalDate from, LocalDate to,
                                                 int page, int size) {
        return PageResponse.of(repository.search(blankToNull(entityType), blankToNull(q),
                        from != null ? from.atStartOfDay() : null,
                        to != null ? to.plusDays(1).atStartOfDay() : null,
                        PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "createdAt"))),
                AuditLogResponse::from);
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
