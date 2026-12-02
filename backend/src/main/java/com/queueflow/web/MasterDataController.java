package com.queueflow.web;

import com.queueflow.dto.MasterDataDtos.*;
import com.queueflow.dto.UserDtos.StatusRequest;
import com.queueflow.service.CatalogService;
import com.queueflow.service.CounterAdminService;
import com.queueflow.service.DepartmentService;
import com.queueflow.service.WorkflowService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Departments, services, counters and workflows. Reads are open to signed-in users; writes are admin-only. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Master data", description = "Departments, services, counters and service workflows")
public class MasterDataController {

    private final DepartmentService departments;
    private final CatalogService catalog;
    private final CounterAdminService counters;
    private final WorkflowService workflows;

    public MasterDataController(DepartmentService departments, CatalogService catalog, CounterAdminService counters,
                                WorkflowService workflows) {
        this.departments = departments;
        this.catalog = catalog;
        this.counters = counters;
        this.workflows = workflows;
    }

    // ---- departments

    @GetMapping("/departments")
    public List<DepartmentResponse> listDepartments(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return departments.list(activeOnly);
    }

    @GetMapping("/departments/{id}")
    public DepartmentResponse getDepartment(@PathVariable Long id) {
        return departments.get(id);
    }

    @PostMapping("/departments")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentResponse createDepartment(@Valid @RequestBody DepartmentRequest req) {
        return departments.create(req);
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public DepartmentResponse updateDepartment(@PathVariable Long id, @Valid @RequestBody DepartmentRequest req) {
        return departments.update(id, req);
    }

    @PatchMapping("/departments/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public DepartmentResponse setDepartmentStatus(@PathVariable Long id, @RequestBody StatusRequest req) {
        return departments.setActive(id, req.active());
    }

    // ---- services

    @GetMapping("/services")
    public List<ServiceResponse> listServices(@RequestParam(required = false) Long departmentId,
                                              @RequestParam(defaultValue = "false") boolean activeOnly) {
        return catalog.list(departmentId, activeOnly);
    }

    @PostMapping("/services")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceResponse createService(@Valid @RequestBody ServiceRequest req) {
        return catalog.create(req);
    }

    @PutMapping("/services/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceResponse updateService(@PathVariable Long id, @Valid @RequestBody ServiceRequest req) {
        return catalog.update(id, req);
    }

    @PatchMapping("/services/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceResponse setServiceStatus(@PathVariable Long id, @RequestBody StatusRequest req) {
        return catalog.setActive(id, req.active());
    }

    // ---- counters

    @GetMapping("/counters")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public List<CounterResponse> listCounters(@RequestParam(required = false) Long departmentId) {
        return counters.list(departmentId);
    }

    @PostMapping("/counters")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CounterResponse createCounter(@Valid @RequestBody CounterRequest req) {
        return counters.create(req);
    }

    @PutMapping("/counters/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public CounterResponse updateCounter(@PathVariable Long id, @Valid @RequestBody CounterRequest req) {
        return counters.update(id, req);
    }

    @PatchMapping("/counters/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public CounterResponse setCounterStatus(@PathVariable Long id, @RequestBody StatusRequest req) {
        return counters.setActive(id, req.active());
    }

    // ---- workflows

    @GetMapping("/workflows")
    public List<WorkflowResponse> listWorkflows(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return workflows.list(activeOnly);
    }

    @GetMapping("/workflows/{id}")
    public WorkflowResponse getWorkflow(@PathVariable Long id) {
        return workflows.get(id);
    }

    @PostMapping("/workflows")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowResponse createWorkflow(@Valid @RequestBody WorkflowRequest req) {
        return workflows.create(req);
    }

    @PutMapping("/workflows/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public WorkflowResponse updateWorkflow(@PathVariable Long id, @Valid @RequestBody WorkflowRequest req) {
        return workflows.update(id, req);
    }

    @PatchMapping("/workflows/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public WorkflowResponse setWorkflowStatus(@PathVariable Long id, @RequestBody StatusRequest req) {
        return workflows.setActive(id, req.active());
    }
}
