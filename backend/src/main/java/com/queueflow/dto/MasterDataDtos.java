package com.queueflow.dto;

import com.queueflow.domain.CounterStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalTime;
import java.util.List;

/** Departments, services, counters and workflows. */
public final class MasterDataDtos {

    private MasterDataDtos() {
    }

    public record IdName(Long id, String name) {
    }

    // ---- Departments -------------------------------------------------------------------------------------

    public record DepartmentRequest(
            @NotBlank @Size(max = 10) @Pattern(regexp = "^[A-Za-z0-9]+$", message = "letters and digits only") String code,
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description,
            @Size(max = 150) String location,
            LocalTime openTime,
            LocalTime closeTime) {
    }

    public record DepartmentResponse(Long id, String code, String name, String description, String location,
                                     LocalTime openTime, LocalTime closeTime, boolean active,
                                     long serviceCount, long counterCount, long openCounterCount) {
    }

    // ---- Services ----------------------------------------------------------------------------------------

    public record ServiceRequest(
            @NotNull Long departmentId,
            @NotBlank @Size(max = 20) @Pattern(regexp = "^[A-Za-z0-9\\-]+$", message = "letters, digits and '-' only") String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @Min(1) @Max(480) int avgServiceMinutes,
            @Min(1) @Max(480) int targetWaitMinutes) {
    }

    public record ServiceResponse(Long id, Long departmentId, String departmentCode, String departmentName,
                                  String code, String name, String description, int avgServiceMinutes,
                                  int targetWaitMinutes, boolean active) {
    }

    // ---- Counters ----------------------------------------------------------------------------------------

    public record CounterRequest(
            @NotNull Long departmentId,
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 100) String name,
            List<Long> serviceIds) {
    }

    public record CounterResponse(Long id, Long departmentId, String departmentCode, String departmentName,
                                  String code, String name, CounterStatus status, Long operatorId,
                                  String operatorName, boolean active, List<IdName> services) {
    }

    // ---- Workflows ---------------------------------------------------------------------------------------

    /**
     * One step of a workflow. {@code key} is a client-chosen identifier, unique within the request, that lets
     * new steps reference each other as prerequisites before they have database ids.
     */
    public record StepRequest(
            @NotBlank String key,
            @NotNull Long serviceId,
            @Min(1) int stepOrder,
            List<String> prerequisiteKeys) {
    }

    public record WorkflowRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_\\-]+$", message = "letters, digits, '_' and '-' only") String code,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description,
            @Size(max = 60) String category,
            @NotEmpty(message = "a workflow needs at least one step") @Valid List<StepRequest> steps) {
    }

    public record StepResponse(Long id, String key, Long serviceId, String serviceName, Long departmentId,
                               String departmentCode, String departmentName, int stepOrder, int avgServiceMinutes,
                               List<Long> prerequisiteIds, List<String> prerequisiteKeys) {
    }

    public record WorkflowResponse(Long id, String code, String name, String description, String category,
                                   boolean active, int estimatedMinutes, List<StepResponse> steps) {
    }
}
