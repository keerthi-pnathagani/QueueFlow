package com.queueflow.dto;

import com.queueflow.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

import static com.queueflow.dto.AuthDtos.PHONE_REGEX;

public final class JourneyDtos {

    private JourneyDtos() {
    }

    /** Customer starts their own journey. */
    public record CreateJourneyRequest(@NotNull Long workflowId, @Size(max = 500) String notes) {
    }

    public record NewCustomer(
            @NotBlank @Size(max = 120) String fullName,
            @Pattern(regexp = PHONE_REGEX, message = "must be a valid phone number") String phone,
            @Email @Size(max = 150) String email) {
    }

    /** Staff registers a walk-in customer, either existing (customerId) or new (newCustomer). */
    public record WalkInJourneyRequest(
            @NotNull Long workflowId,
            Long customerId,
            @Valid NewCustomer newCustomer,
            Priority priority,
            @Size(max = 500) String notes) {
    }

    public record ReasonRequest(@Size(max = 300) String reason) {
    }

    public record CompleteStageRequest(@Size(max = 1000) String notes) {
    }

    public record TransferRequest(@NotNull Long targetCounterId, @Size(max = 300) String reason) {
    }

    public record ReferralRequest(
            @NotNull Long serviceId,
            @Size(max = 500) String notes,
            /* When true, stages that waited on the current stage will also wait for the referral. */
            Boolean blocksDownstream) {
    }

    public record PriorityRequest(@NotNull Priority priority) {
    }

    public record StageResponse(Long id, Long journeyId, int stepOrder, Long serviceId, String serviceName,
                                Long departmentId, String departmentCode, String departmentName,
                                String departmentLocation, StageStatus status, String tokenNumber,
                                Long counterId, String counterName, String servedByName,
                                LocalDateTime queuedAt, LocalDateTime calledAt, LocalDateTime startedAt,
                                LocalDateTime completedAt, int recallCount, String notes, String statusReason,
                                List<Long> prerequisiteIds, boolean referral,
                                Integer queuePosition, Integer estimatedWaitMinutes) {
    }

    public record JourneyResponse(Long id, String referenceNo, Long customerId, String customerName,
                                  String customerPhone, Long workflowId, String workflowName,
                                  JourneyStatus status, Priority priority, JourneyChannel channel, String notes,
                                  LocalDateTime createdAt, LocalDateTime completedAt, LocalDateTime cancelledAt,
                                  String cancelReason, int progressPercent, int estimatedRemainingMinutes,
                                  StageResponse currentStage, List<StageResponse> stages) {
    }

    public record JourneySummary(Long id, String referenceNo, String customerName, String customerPhone,
                                 String workflowName, JourneyStatus status, Priority priority,
                                 JourneyChannel channel, int progressPercent, String currentLocation,
                                 LocalDateTime createdAt, LocalDateTime completedAt) {
    }
}
