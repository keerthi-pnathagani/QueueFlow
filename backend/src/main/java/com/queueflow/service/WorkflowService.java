package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.ServiceOffering;
import com.queueflow.domain.Workflow;
import com.queueflow.domain.WorkflowStep;
import com.queueflow.dto.MasterDataDtos.*;
import com.queueflow.repository.ServiceOfferingRepository;
import com.queueflow.repository.WorkflowRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Service journey templates: a directed acyclic graph of steps across departments. */
@Service
public class WorkflowService {

    private final WorkflowRepository workflows;
    private final ServiceOfferingRepository services;
    private final AuditService audit;

    public WorkflowService(WorkflowRepository workflows, ServiceOfferingRepository services, AuditService audit) {
        this.workflows = workflows;
        this.services = services;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<WorkflowResponse> list(boolean activeOnly) {
        return workflows.search(activeOnly).stream().map(WorkflowService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public WorkflowResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public WorkflowResponse create(WorkflowRequest req) {
        String code = req.code().trim().toUpperCase();
        if (workflows.existsByCodeIgnoreCase(code)) {
            throw Errors.conflict("CODE_TAKEN", "Workflow code already exists: " + code);
        }
        Workflow w = new Workflow();
        w.setCode(code);
        applyHeader(w, req);
        workflows.save(w);
        applySteps(w, req.steps());
        audit.record("WORKFLOW_CREATED", "WORKFLOW", w.getId(), code + " (" + req.steps().size() + " steps)");
        return toResponse(w);
    }

    @Transactional
    public WorkflowResponse update(Long id, WorkflowRequest req) {
        Workflow w = find(id);
        String code = req.code().trim().toUpperCase();
        if (!w.getCode().equalsIgnoreCase(code)) {
            if (workflows.existsByCodeIgnoreCase(code)) {
                throw Errors.conflict("CODE_TAKEN", "Workflow code already exists: " + code);
            }
            w.setCode(code);
        }
        applyHeader(w, req);
        // Replace the step graph. Running journeys keep their own copy, so they are unaffected.
        w.getSteps().forEach(s -> s.getPrerequisites().clear());
        w.getSteps().clear();
        workflows.flush();
        applySteps(w, req.steps());
        audit.record("WORKFLOW_UPDATED", "WORKFLOW", id, code + " (" + req.steps().size() + " steps)");
        return toResponse(w);
    }

    @Transactional
    public WorkflowResponse setActive(Long id, boolean active) {
        Workflow w = find(id);
        w.setActive(active);
        audit.record(active ? "WORKFLOW_ACTIVATED" : "WORKFLOW_DEACTIVATED", "WORKFLOW", id, w.getCode());
        return toResponse(w);
    }

    Workflow find(Long id) {
        return workflows.findById(id).orElseThrow(() -> Errors.notFound("Workflow", id));
    }

    private void applyHeader(Workflow w, WorkflowRequest req) {
        w.setName(req.name().trim());
        w.setDescription(req.description());
        w.setCategory(req.category() == null || req.category().isBlank() ? "General" : req.category().trim());
    }

    private void applySteps(Workflow w, List<StepRequest> steps) {
        validateGraph(steps);
        Map<String, WorkflowStep> byKey = new LinkedHashMap<>();
        for (StepRequest sr : steps) {
            ServiceOffering service = services.findWithDepartmentById(sr.serviceId())
                    .orElseThrow(() -> Errors.notFound("Service", sr.serviceId()));
            if (!service.isActive()) {
                throw Errors.badRequest("SERVICE_INACTIVE", "Service " + service.getCode() + " is inactive");
            }
            WorkflowStep step = new WorkflowStep();
            step.setWorkflow(w);
            step.setService(service);
            step.setStepOrder(sr.stepOrder());
            w.getSteps().add(step);
            byKey.put(sr.key(), step);
        }
        for (StepRequest sr : steps) {
            if (sr.prerequisiteKeys() != null) {
                sr.prerequisiteKeys().forEach(k -> byKey.get(sr.key()).getPrerequisites().add(byKey.get(k)));
            }
        }
        workflows.saveAndFlush(w);
    }

    /** Keys unique, references valid, no self-dependency, and no cycles (Kahn's algorithm). */
    static void validateGraph(List<StepRequest> steps) {
        Set<String> keys = new HashSet<>();
        for (StepRequest s : steps) {
            if (!keys.add(s.key())) {
                throw Errors.badRequest("DUPLICATE_STEP_KEY", "Duplicate step key: " + s.key());
            }
        }
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> next = new HashMap<>();
        for (StepRequest s : steps) {
            inDegree.putIfAbsent(s.key(), 0);
            for (String p : Optional.ofNullable(s.prerequisiteKeys()).orElse(List.of())) {
                if (!keys.contains(p)) {
                    throw Errors.badRequest("UNKNOWN_PREREQUISITE", "Unknown prerequisite step: " + p);
                }
                if (p.equals(s.key())) {
                    throw Errors.badRequest("SELF_DEPENDENCY", "A step cannot depend on itself");
                }
                inDegree.merge(s.key(), 1, Integer::sum);
                next.computeIfAbsent(p, k -> new ArrayList<>()).add(s.key());
            }
        }
        Deque<String> ready = new ArrayDeque<>();
        inDegree.forEach((k, d) -> {
            if (d == 0) ready.add(k);
        });
        int visited = 0;
        while (!ready.isEmpty()) {
            String k = ready.poll();
            visited++;
            for (String n : next.getOrDefault(k, List.of())) {
                if (inDegree.merge(n, -1, Integer::sum) == 0) {
                    ready.add(n);
                }
            }
        }
        if (visited != steps.size()) {
            throw Errors.badRequest("CYCLIC_DEPENDENCY", "Step prerequisites form a cycle");
        }
    }

    static WorkflowResponse toResponse(Workflow w) {
        List<StepResponse> steps = w.getSteps().stream().map(s -> {
            ServiceOffering svc = s.getService();
            List<WorkflowStep> pre = s.getPrerequisites().stream()
                    .sorted(Comparator.comparing(WorkflowStep::getStepOrder)).toList();
            return new StepResponse(s.getId(), String.valueOf(s.getId()), svc.getId(), svc.getName(),
                    svc.getDepartment().getId(), svc.getDepartment().getCode(), svc.getDepartment().getName(),
                    s.getStepOrder(), svc.getAvgServiceMinutes(),
                    pre.stream().map(WorkflowStep::getId).toList(),
                    pre.stream().map(p -> String.valueOf(p.getId())).toList());
        }).toList();
        return new WorkflowResponse(w.getId(), w.getCode(), w.getName(), w.getDescription(), w.getCategory(),
                w.isActive(), criticalPathMinutes(w.getSteps()), steps);
    }

    /** Longest chain of service time through the graph: the minimum possible journey duration. */
    static int criticalPathMinutes(List<WorkflowStep> steps) {
        Map<Long, Integer> memo = new HashMap<>();
        int max = 0;
        for (WorkflowStep s : steps) {
            max = Math.max(max, finishTime(s, memo));
        }
        return max;
    }

    private static int finishTime(WorkflowStep s, Map<Long, Integer> memo) {
        Integer cached = memo.get(s.getId());
        if (cached != null) {
            return cached;
        }
        int start = 0;
        for (WorkflowStep p : s.getPrerequisites()) {
            start = Math.max(start, finishTime(p, memo));
        }
        int result = start + s.getService().getAvgServiceMinutes();
        memo.put(s.getId(), result);
        return result;
    }
}
