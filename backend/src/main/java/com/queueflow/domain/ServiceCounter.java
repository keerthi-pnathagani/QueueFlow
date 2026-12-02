package com.queueflow.domain;

import com.queueflow.common.BaseEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/** A physical service point (desk, window, room) inside a department. */
@Entity
@Table(name = "counters")
public class ServiceCounter extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CounterStatus status = CounterStatus.CLOSED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_id")
    private User operator;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "status_changed_at")
    private LocalDateTime statusChangedAt;

    @Version
    private long version;

    /** Services this counter can deliver. Empty means "all services of the department". */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "counter_services",
            joinColumns = @JoinColumn(name = "counter_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    private Set<ServiceOffering> services = new HashSet<>();

    public boolean canServe(ServiceOffering service) {
        return services.isEmpty() || services.stream().anyMatch(s -> s.getId().equals(service.getId()));
    }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public CounterStatus getStatus() { return status; }
    public void setStatus(CounterStatus status) {
        this.status = status;
        this.statusChangedAt = LocalDateTime.now();
    }
    public User getOperator() { return operator; }
    public void setOperator(User operator) { this.operator = operator; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getStatusChangedAt() { return statusChangedAt; }
    public long getVersion() { return version; }
    public Set<ServiceOffering> getServices() { return services; }
    public void setServices(Set<ServiceOffering> services) { this.services = services; }
}
