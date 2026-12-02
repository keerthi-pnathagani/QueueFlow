package com.queueflow.repository;

import com.queueflow.domain.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            select a from AuditLog a
            where (:entityType is null or a.entityType = :entityType)
              and (:from is null or a.createdAt >= :from)
              and (:to is null or a.createdAt < :to)
              and (:q is null or lower(a.action) like lower(concat('%', :q, '%'))
                   or lower(a.actorName) like lower(concat('%', :q, '%'))
                   or lower(a.details) like lower(concat('%', :q, '%')))
            """)
    Page<AuditLog> search(String entityType, String q, LocalDateTime from, LocalDateTime to, Pageable pageable);
}
