package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.CounterStatus;
import com.queueflow.domain.Department;
import com.queueflow.dto.MasterDataDtos.DepartmentRequest;
import com.queueflow.dto.MasterDataDtos.DepartmentResponse;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.ServiceCounterRepository;
import com.queueflow.repository.ServiceOfferingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DepartmentService {

    private final DepartmentRepository departments;
    private final ServiceOfferingRepository services;
    private final ServiceCounterRepository counters;
    private final AuditService audit;

    public DepartmentService(DepartmentRepository departments, ServiceOfferingRepository services,
                             ServiceCounterRepository counters, AuditService audit) {
        this.departments = departments;
        this.services = services;
        this.counters = counters;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<DepartmentResponse> list(boolean activeOnly) {
        List<Department> list = activeOnly ? departments.findByActiveTrueOrderByNameAsc()
                : departments.findAllByOrderByNameAsc();
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public DepartmentResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest req) {
        String code = req.code().trim().toUpperCase();
        if (departments.existsByCodeIgnoreCase(code)) {
            throw Errors.conflict("CODE_TAKEN", "Department code already exists: " + code);
        }
        Department d = new Department();
        d.setCode(code);
        apply(d, req);
        departments.save(d);
        audit.record("DEPARTMENT_CREATED", "DEPARTMENT", d.getId(), code + " " + d.getName());
        return toResponse(d);
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest req) {
        Department d = find(id);
        String code = req.code().trim().toUpperCase();
        if (!d.getCode().equalsIgnoreCase(code)) {
            if (departments.existsByCodeIgnoreCase(code)) {
                throw Errors.conflict("CODE_TAKEN", "Department code already exists: " + code);
            }
            d.setCode(code);
        }
        apply(d, req);
        audit.record("DEPARTMENT_UPDATED", "DEPARTMENT", id, code);
        return toResponse(d);
    }

    @Transactional
    public DepartmentResponse setActive(Long id, boolean active) {
        Department d = find(id);
        if (!active && counters.countByDepartmentIdAndStatus(id, CounterStatus.OPEN) > 0) {
            throw Errors.conflict("DEPARTMENT_IN_USE", "Close all open counters before deactivating the department");
        }
        d.setActive(active);
        audit.record(active ? "DEPARTMENT_ACTIVATED" : "DEPARTMENT_DEACTIVATED", "DEPARTMENT", id, d.getCode());
        return toResponse(d);
    }

    private void apply(Department d, DepartmentRequest req) {
        if (req.openTime() != null && req.closeTime() != null && !req.closeTime().isAfter(req.openTime())) {
            throw Errors.badRequest("INVALID_HOURS", "Closing time must be after opening time");
        }
        d.setName(req.name().trim());
        d.setDescription(req.description());
        d.setLocation(req.location());
        d.setOpenTime(req.openTime());
        d.setCloseTime(req.closeTime());
    }

    Department find(Long id) {
        return departments.findById(id).orElseThrow(() -> Errors.notFound("Department", id));
    }

    private DepartmentResponse toResponse(Department d) {
        return new DepartmentResponse(d.getId(), d.getCode(), d.getName(), d.getDescription(), d.getLocation(),
                d.getOpenTime(), d.getCloseTime(), d.isActive(),
                services.countByDepartmentId(d.getId()), counters.countByDepartmentId(d.getId()),
                counters.countByDepartmentIdAndStatus(d.getId(), CounterStatus.OPEN));
    }
}
