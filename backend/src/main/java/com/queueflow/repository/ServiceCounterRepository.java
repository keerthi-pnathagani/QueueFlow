package com.queueflow.repository;

import com.queueflow.domain.CounterStatus;
import com.queueflow.domain.ServiceCounter;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceCounterRepository extends JpaRepository<ServiceCounter, Long> {

    boolean existsByDepartmentIdAndCodeIgnoreCase(Long departmentId, String code);

    @EntityGraph(attributePaths = {"department", "operator", "services"})
    @Query("""
            select c from ServiceCounter c
            where (:departmentId is null or c.department.id = :departmentId)
            order by c.department.name, c.code
            """)
    List<ServiceCounter> search(Long departmentId);

    @EntityGraph(attributePaths = {"department", "operator", "services"})
    @Query("select c from ServiceCounter c where c.id = :id")
    Optional<ServiceCounter> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"services", "operator"})
    List<ServiceCounter> findByDepartmentIdAndActiveTrueAndStatusIn(Long departmentId, Collection<CounterStatus> statuses);

    @EntityGraph(attributePaths = {"department", "services"})
    List<ServiceCounter> findByOperatorIdAndStatusIn(Long operatorId, Collection<CounterStatus> statuses);

    long countByDepartmentId(Long departmentId);

    long countByDepartmentIdAndStatus(Long departmentId, CounterStatus status);
}
