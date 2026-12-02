package com.queueflow.domain;

import com.queueflow.common.BaseEntity;
import jakarta.persistence.*;

/** A service delivered by a department (e.g. "Blood Test" in Laboratory). */
@Entity
@Table(name = "services")
public class ServiceOffering extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "avg_service_minutes", nullable = false)
    private int avgServiceMinutes = 5;

    /** SLA: maximum acceptable wait before the customer is called. */
    @Column(name = "target_wait_minutes", nullable = false)
    private int targetWaitMinutes = 15;

    @Column(nullable = false)
    private boolean active = true;

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getAvgServiceMinutes() { return avgServiceMinutes; }
    public void setAvgServiceMinutes(int avgServiceMinutes) { this.avgServiceMinutes = avgServiceMinutes; }
    public int getTargetWaitMinutes() { return targetWaitMinutes; }
    public void setTargetWaitMinutes(int targetWaitMinutes) { this.targetWaitMinutes = targetWaitMinutes; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
