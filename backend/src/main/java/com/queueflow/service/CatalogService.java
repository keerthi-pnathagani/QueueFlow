package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.Department;
import com.queueflow.domain.ServiceOffering;
import com.queueflow.dto.MasterDataDtos.ServiceRequest;
import com.queueflow.dto.MasterDataDtos.ServiceResponse;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.ServiceOfferingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Services offered by departments. */
@Service
public class CatalogService {

    private final ServiceOfferingRepository services;
    private final DepartmentRepository departments;
    private final AuditService audit;

    public CatalogService(ServiceOfferingRepository services, DepartmentRepository departments, AuditService audit) {
        this.services = services;
        this.departments = departments;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> list(Long departmentId, boolean activeOnly) {
        return services.search(departmentId, activeOnly).stream().map(CatalogService::toResponse).toList();
    }

    @Transactional
    public ServiceResponse create(ServiceRequest req) {
        String code = req.code().trim().toUpperCase();
        if (services.existsByCodeIgnoreCase(code)) {
            throw Errors.conflict("CODE_TAKEN", "Service code already exists: " + code);
        }
        ServiceOffering s = new ServiceOffering();
        s.setCode(code);
        apply(s, req);
        services.save(s);
        audit.record("SERVICE_CREATED", "SERVICE", s.getId(), code + " " + s.getName());
        return toResponse(s);
    }

    @Transactional
    public ServiceResponse update(Long id, ServiceRequest req) {
        ServiceOffering s = find(id);
        String code = req.code().trim().toUpperCase();
        if (!s.getCode().equalsIgnoreCase(code)) {
            if (services.existsByCodeIgnoreCase(code)) {
                throw Errors.conflict("CODE_TAKEN", "Service code already exists: " + code);
            }
            s.setCode(code);
        }
        if (!s.getDepartment().getId().equals(req.departmentId())) {
            throw Errors.badRequest("DEPARTMENT_IMMUTABLE",
                    "A service cannot be moved to another department; create a new service instead");
        }
        apply(s, req);
        audit.record("SERVICE_UPDATED", "SERVICE", id, code);
        return toResponse(s);
    }

    @Transactional
    public ServiceResponse setActive(Long id, boolean active) {
        ServiceOffering s = find(id);
        s.setActive(active);
        audit.record(active ? "SERVICE_ACTIVATED" : "SERVICE_DEACTIVATED", "SERVICE", id, s.getCode());
        return toResponse(s);
    }

    private void apply(ServiceOffering s, ServiceRequest req) {
        Department d = departments.findById(req.departmentId())
                .orElseThrow(() -> Errors.notFound("Department", req.departmentId()));
        s.setDepartment(d);
        s.setName(req.name().trim());
        s.setDescription(req.description());
        s.setAvgServiceMinutes(req.avgServiceMinutes());
        s.setTargetWaitMinutes(req.targetWaitMinutes());
    }

    ServiceOffering find(Long id) {
        return services.findWithDepartmentById(id).orElseThrow(() -> Errors.notFound("Service", id));
    }

    static ServiceResponse toResponse(ServiceOffering s) {
        Department d = s.getDepartment();
        return new ServiceResponse(s.getId(), d.getId(), d.getCode(), d.getName(), s.getCode(), s.getName(),
                s.getDescription(), s.getAvgServiceMinutes(), s.getTargetWaitMinutes(), s.isActive());
    }
}
