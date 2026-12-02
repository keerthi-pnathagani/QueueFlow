package com.queueflow.repository;

import com.queueflow.domain.JourneyStage;
import com.queueflow.domain.StageStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface JourneyStageRepository extends JpaRepository<JourneyStage, Long> {

    String QUEUE_ORDER = " order by s.priorityRank desc, s.queuedAt asc, s.id asc";

    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "department", "counter"})
    @Query("select s from JourneyStage s where s.id = :id")
    Optional<JourneyStage> findDetailedById(Long id);

    /** Waiting tickets of a department in service order (priority, then longest wait). */
    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "counter"})
    @Query("select s from JourneyStage s where s.department.id = :departmentId"
            + " and s.status = com.queueflow.domain.StageStatus.WAITING" + QUEUE_ORDER)
    List<JourneyStage> findWaitingByDepartment(Long departmentId);

    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "counter", "servedBy"})
    @Query("select s from JourneyStage s where s.department.id = :departmentId and s.status in :statuses"
            + QUEUE_ORDER)
    List<JourneyStage> findByDepartmentAndStatuses(Long departmentId, Collection<StageStatus> statuses);

    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "department", "counter", "servedBy"})
    @Query("select s from JourneyStage s where s.status in :statuses" + QUEUE_ORDER)
    List<JourneyStage> findByStatuses(Collection<StageStatus> statuses);

    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "department"})
    @Query("select s from JourneyStage s where s.counter.id = :counterId and s.status in :statuses" + QUEUE_ORDER)
    List<JourneyStage> findByCounterAndStatuses(Long counterId, Collection<StageStatus> statuses);

    @EntityGraph(attributePaths = {"service", "department", "counter", "servedBy", "prerequisites"})
    List<JourneyStage> findByJourneyIdOrderByStepOrderAscIdAsc(Long journeyId);

    /** Customers currently at a counter somewhere; they are skipped by call-next but keep their place. */
    @Query("select distinct s.journey.customer.id from JourneyStage s where s.status in"
            + " (com.queueflow.domain.StageStatus.CALLED, com.queueflow.domain.StageStatus.IN_SERVICE)")
    Set<Long> findBusyCustomerIds();

    /** Stages that have the given stage as prerequisite. */
    @Query("select s from JourneyStage s join s.prerequisites p where p.id = :stageId")
    List<JourneyStage> findDependents(Long stageId);

    /** [startedAt, completedAt] pairs of recently completed stages, for rolling average service time. */
    @Query("""
            select s.startedAt, s.completedAt from JourneyStage s
            where s.department.id = :departmentId and s.status = com.queueflow.domain.StageStatus.COMPLETED
              and s.completedAt >= :since and s.startedAt is not null
            """)
    List<Object[]> findServiceTimes(Long departmentId, LocalDateTime since);

    @Query("""
            select s.startedAt, s.completedAt from JourneyStage s
            where s.counter.id = :counterId and s.status = com.queueflow.domain.StageStatus.COMPLETED
              and s.completedAt >= :since and s.startedAt is not null
            """)
    List<Object[]> findCounterServiceTimes(Long counterId, LocalDateTime since);

    long countByCounterIdAndStatusAndCompletedAtGreaterThanEqual(Long counterId, StageStatus status, LocalDateTime since);

    @EntityGraph(attributePaths = {"journey", "journey.customer", "service", "department", "counter", "servedBy"})
    @Query("select s from JourneyStage s where s.queuedAt >= :from and s.queuedAt < :to")
    List<JourneyStage> findQueuedBetween(LocalDateTime from, LocalDateTime to);

    @EntityGraph(attributePaths = {"journey", "service", "department", "counter"})
    @Query("""
            select s from JourneyStage s
            where s.status in (com.queueflow.domain.StageStatus.CALLED, com.queueflow.domain.StageStatus.IN_SERVICE)
              and s.counter.department.id = :departmentId
            order by s.calledAt desc
            """)
    List<JourneyStage> findNowServing(Long departmentId);
}
