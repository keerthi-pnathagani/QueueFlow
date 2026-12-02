package com.queueflow.repository;

import com.queueflow.domain.ServiceOffering;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<ServiceOffering> findByCodeIgnoreCase(String code);

    @EntityGraph(attributePaths = "department")
    @Query("""
            select s from ServiceOffering s
            where (:departmentId is null or s.department.id = :departmentId)
              and (:activeOnly = false or s.active = true)
            order by s.department.name, s.name
            """)
    List<ServiceOffering> search(Long departmentId, boolean activeOnly);

    @EntityGraph(attributePaths = "department")
    @Query("select s from ServiceOffering s where s.id = :id")
    Optional<ServiceOffering> findWithDepartmentById(Long id);

    long countByDepartmentId(Long departmentId);
}
