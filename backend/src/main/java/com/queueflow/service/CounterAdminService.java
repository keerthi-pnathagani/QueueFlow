package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.CounterStatus;
import com.queueflow.domain.Department;
import com.queueflow.domain.ServiceCounter;
import com.queueflow.domain.ServiceOffering;
import com.queueflow.dto.MasterDataDtos.CounterRequest;
import com.queueflow.dto.MasterDataDtos.CounterResponse;
import com.queueflow.dto.MasterDataDtos.IdName;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.ServiceCounterRepository;
import com.queueflow.repository.ServiceOfferingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Counter master data (creation, capabilities). Operational state changes live in QueueOperationsService. */
@Service
public class CounterAdminService {

    private final ServiceCounterRepository counters;
    private final DepartmentRepository departments;
    private final ServiceOfferingRepository services;
    private final AuditService audit;

    public CounterAdminService(ServiceCounterRepository counters, DepartmentRepository departments,
                               ServiceOfferingRepository services, AuditService audit) {
        this.counters = counters;
        this.departments = departments;
        this.services = services;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CounterResponse> list(Long departmentId) {
        return counters.search(departmentId).stream().map(CounterAdminService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CounterResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public CounterResponse create(CounterRequest req) {
        Department d = departments.findById(req.departmentId())
                .orElseThrow(() -> Errors.notFound("Department", req.departmentId()));
        String code = req.code().trim().toUpperCase();
        if (counters.existsByDepartmentIdAndCodeIgnoreCase(d.getId(), code)) {
            throw Errors.conflict("CODE_TAKEN", "Counter code already exists in this department: " + code);
        }
        ServiceCounter c = new ServiceCounter();
        c.setDepartment(d);
        c.setCode(code);
        c.setName(req.name().trim());
        c.setStatus(CounterStatus.CLOSED);
        c.setServices(resolveServices(d, req.serviceIds()));
        counters.save(c);
        audit.record("COUNTER_CREATED", "COUNTER", c.getId(), d.getCode() + "/" + code);
        return toResponse(c);
    }

    @Transactional
    public CounterResponse update(Long id, CounterRequest req) {
        ServiceCounter c = find(id);
        if (!c.getDepartment().getId().equals(req.departmentId())) {
            throw Errors.badRequest("DEPARTMENT_IMMUTABLE", "A counter cannot be moved to another department");
        }
        String code = req.code().trim().toUpperCase();
        if (!c.getCode().equalsIgnoreCase(code)) {
            if (counters.existsByDepartmentIdAndCodeIgnoreCase(c.getDepartment().getId(), code)) {
                throw Errors.conflict("CODE_TAKEN", "Counter code already exists in this department: " + code);
            }
            c.setCode(code);
        }
        c.setName(req.name().trim());
        c.setServices(resolveServices(c.getDepartment(), req.serviceIds()));
        audit.record("COUNTER_UPDATED", "COUNTER", id, code);
        return toResponse(c);
    }

    @Transactional
    public CounterResponse setActive(Long id, boolean active) {
        ServiceCounter c = find(id);
        if (!active && c.getStatus() != CounterStatus.CLOSED) {
            throw Errors.conflict("COUNTER_IN_USE", "Close the counter before deactivating it");
        }
        c.setActive(active);
        audit.record(active ? "COUNTER_ACTIVATED" : "COUNTER_DEACTIVATED", "COUNTER", id, c.getCode());
        return toResponse(c);
    }

    private Set<ServiceOffering> resolveServices(Department d, List<Long> ids) {
        Set<ServiceOffering> result = new HashSet<>();
        if (ids == null) {
            return result;
        }
        for (Long sid : ids) {
            ServiceOffering s = services.findWithDepartmentById(sid).orElseThrow(() -> Errors.notFound("Service", sid));
            if (!s.getDepartment().getId().equals(d.getId())) {
                throw Errors.badRequest("SERVICE_DEPARTMENT_MISMATCH",
                        "Service " + s.getCode() + " does not belong to department " + d.getCode());
            }
            result.add(s);
        }
        return result;
    }

    ServiceCounter find(Long id) {
        return counters.findDetailedById(id).orElseThrow(() -> Errors.notFound("Counter", id));
    }

    public static CounterResponse toResponse(ServiceCounter c) {
        Department d = c.getDepartment();
        List<IdName> svc = c.getServices().stream()
                .sorted(Comparator.comparing(ServiceOffering::getName))
                .map(s -> new IdName(s.getId(), s.getName())).toList();
        return new CounterResponse(c.getId(), d.getId(), d.getCode(), d.getName(), c.getCode(), c.getName(),
                c.getStatus(), c.getOperator() != null ? c.getOperator().getId() : null,
                c.getOperator() != null ? c.getOperator().getFullName() : null, c.isActive(), svc);
    }
}
