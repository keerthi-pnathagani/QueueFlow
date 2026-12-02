package com.queueflow.repository;

import com.queueflow.domain.EmailMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface EmailMessageRepository extends JpaRepository<EmailMessage, Long> {

    /** Atomically claims a message for sending; returns 1 only for the single winner. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update EmailMessage m set m.status = com.queueflow.domain.EmailMessage.Status.SENDING, m.updatedAt = :now
            where m.id = :id and m.status in (com.queueflow.domain.EmailMessage.Status.PENDING,
                                              com.queueflow.domain.EmailMessage.Status.FAILED)
            """)
    int claim(Long id, LocalDateTime now);

    @Query("""
            select m.id from EmailMessage m
            where m.status in (com.queueflow.domain.EmailMessage.Status.PENDING, com.queueflow.domain.EmailMessage.Status.FAILED)
              and m.attempts < :maxAttempts and (m.nextAttemptAt is null or m.nextAttemptAt <= :now)
            order by m.id
            """)
    List<Long> findDue(int maxAttempts, LocalDateTime now, Pageable pageable);

    /** Messages stuck in SENDING (e.g. the app stopped mid-send) go back to the retry queue. */
    @Modifying
    @Query("""
            update EmailMessage m set m.status = com.queueflow.domain.EmailMessage.Status.FAILED,
                   m.lastError = 'Interrupted while sending'
            where m.status = com.queueflow.domain.EmailMessage.Status.SENDING and m.updatedAt < :before
            """)
    int releaseStuck(LocalDateTime before);

    @Query("""
            select m from EmailMessage m
            where m.status in :statuses
              and (:q is null or lower(m.recipient) like lower(concat('%', :q, '%'))
                   or lower(m.subject) like lower(concat('%', :q, '%'))
                   or lower(m.category) like lower(concat('%', :q, '%')))
            """)
    Page<EmailMessage> search(Collection<EmailMessage.Status> statuses, String q, Pageable pageable);
}
