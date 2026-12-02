package com.queueflow.domain;

import com.queueflow.common.BaseEntity;
import jakarta.persistence.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/** One department visit within a journey. Acts as the queue ticket once activated. */
@Entity
@Table(name = "journey_stages")
public class JourneyStage extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journey_id", nullable = false)
    private Journey journey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private ServiceOffering service;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StageStatus status = StageStatus.LOCKED;

    @Column(name = "priority_rank", nullable = false)
    private int priorityRank;

    @Column(name = "token_number", length = 20)
    private String tokenNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counter_id")
    private ServiceCounter counter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "served_by_id")
    private User servedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "referred_from_id")
    private JourneyStage referredFrom;

    /** When the stage entered the queue; defines its place in line. */
    @Column(name = "queued_at")
    private LocalDateTime queuedAt;

    @Column(name = "called_at")
    private LocalDateTime calledAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "recall_count", nullable = false)
    private int recallCount;

    @Column(length = 1000)
    private String notes;

    @Column(name = "status_reason", length = 300)
    private String statusReason;

    @Version
    private long version;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "journey_stage_prerequisites",
            joinColumns = @JoinColumn(name = "stage_id"),
            inverseJoinColumns = @JoinColumn(name = "prerequisite_stage_id"))
    private Set<JourneyStage> prerequisites = new HashSet<>();

    /** Minutes between entering the queue and being called (null if not called yet). */
    public Long waitMinutes() {
        return queuedAt != null && calledAt != null ? Duration.between(queuedAt, calledAt).toMinutes() : null;
    }

    public Journey getJourney() { return journey; }
    public void setJourney(Journey journey) { this.journey = journey; }
    public ServiceOffering getService() { return service; }
    public void setService(ServiceOffering service) { this.service = service; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public int getStepOrder() { return stepOrder; }
    public void setStepOrder(int stepOrder) { this.stepOrder = stepOrder; }
    public StageStatus getStatus() { return status; }
    public void setStatus(StageStatus status) { this.status = status; }
    public int getPriorityRank() { return priorityRank; }
    public void setPriorityRank(int priorityRank) { this.priorityRank = priorityRank; }
    public String getTokenNumber() { return tokenNumber; }
    public void setTokenNumber(String tokenNumber) { this.tokenNumber = tokenNumber; }
    public ServiceCounter getCounter() { return counter; }
    public void setCounter(ServiceCounter counter) { this.counter = counter; }
    public User getServedBy() { return servedBy; }
    public void setServedBy(User servedBy) { this.servedBy = servedBy; }
    public JourneyStage getReferredFrom() { return referredFrom; }
    public void setReferredFrom(JourneyStage referredFrom) { this.referredFrom = referredFrom; }
    public LocalDateTime getQueuedAt() { return queuedAt; }
    public void setQueuedAt(LocalDateTime queuedAt) { this.queuedAt = queuedAt; }
    public LocalDateTime getCalledAt() { return calledAt; }
    public void setCalledAt(LocalDateTime calledAt) { this.calledAt = calledAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public int getRecallCount() { return recallCount; }
    public void setRecallCount(int recallCount) { this.recallCount = recallCount; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }
    public Set<JourneyStage> getPrerequisites() { return prerequisites; }
}
