package com.queueflow.repository;

import com.queueflow.domain.Journey;
import com.queueflow.domain.JourneyStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface JourneyRepository extends JpaRepository<Journey, Long> {

    @EntityGraph(attributePaths = "customer")
    Optional<Journey> findByReferenceNoIgnoreCase(String referenceNo);

    @EntityGraph(attributePaths = "customer")
    List<Journey> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    @EntityGraph(attributePaths = "customer")
    List<Journey> findByCustomerIdAndStatusOrderByCreatedAtDesc(Long customerId, JourneyStatus status);

    @EntityGraph(attributePaths = "customer")
    @Query("""
            select j from Journey j
            where (:status is null or j.status = :status)
              and (:from is null or j.createdAt >= :from)
              and (:to is null or j.createdAt < :to)
              and (:q is null or lower(j.referenceNo) like lower(concat('%', :q, '%'))
                   or lower(j.customer.fullName) like lower(concat('%', :q, '%'))
                   or j.customer.phone like concat('%', :q, '%'))
            """)
    Page<Journey> search(JourneyStatus status, String q, LocalDateTime from, LocalDateTime to, Pageable pageable);

    List<Journey> findByStatusAndCreatedAtBefore(JourneyStatus status, LocalDateTime before);

    @EntityGraph(attributePaths = "customer")
    List<Journey> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(LocalDateTime from, LocalDateTime to);

    long countByCreatedAtGreaterThanEqual(LocalDateTime from);
}
