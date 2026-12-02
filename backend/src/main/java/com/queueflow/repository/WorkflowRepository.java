package com.queueflow.repository;

import com.queueflow.domain.Workflow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WorkflowRepository extends JpaRepository<Workflow, Long> {

    boolean existsByCodeIgnoreCase(String code);

    @Query("select w from Workflow w where (:activeOnly = false or w.active = true) order by w.category, w.name")
    List<Workflow> search(boolean activeOnly);

    @Query("select count(s) > 0 from WorkflowStep s where s.service.id = :serviceId")
    boolean isServiceUsed(Long serviceId);
}
