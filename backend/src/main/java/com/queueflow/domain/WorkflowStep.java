package com.queueflow.domain;

import jakarta.persistence.*;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "workflow_steps")
public class WorkflowStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private ServiceOffering service;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "workflow_step_prerequisites",
            joinColumns = @JoinColumn(name = "step_id"),
            inverseJoinColumns = @JoinColumn(name = "prerequisite_step_id"))
    private Set<WorkflowStep> prerequisites = new HashSet<>();

    public Long getId() { return id; }
    public Workflow getWorkflow() { return workflow; }
    public void setWorkflow(Workflow workflow) { this.workflow = workflow; }
    public ServiceOffering getService() { return service; }
    public void setService(ServiceOffering service) { this.service = service; }
    public int getStepOrder() { return stepOrder; }
    public void setStepOrder(int stepOrder) { this.stepOrder = stepOrder; }
    public Set<WorkflowStep> getPrerequisites() { return prerequisites; }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof WorkflowStep other && id != null && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return WorkflowStep.class.hashCode();
    }
}
