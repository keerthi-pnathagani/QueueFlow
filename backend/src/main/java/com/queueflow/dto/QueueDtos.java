package com.queueflow.dto;

import com.queueflow.domain.Priority;
import com.queueflow.domain.StageStatus;
import com.queueflow.dto.JourneyDtos.JourneyResponse;
import com.queueflow.dto.MasterDataDtos.CounterResponse;

import java.time.LocalDateTime;
import java.util.List;

public final class QueueDtos {

    private QueueDtos() {
    }

    public record QueueTicket(Long stageId, Long journeyId, String referenceNo, String tokenNumber,
                              Long customerId, String customerName, String customerPhone, Long serviceId,
                              String serviceName, StageStatus status, Priority priority, LocalDateTime queuedAt,
                              long waitingMinutes, Long counterId, String counterName, int position,
                              boolean busyElsewhere, boolean slaBreached) {
    }

    public record CounterStats(long servedToday, double avgServiceMinutesToday) {
    }

    public record CounterConsole(CounterResponse counter, QueueTicket current, JourneyResponse currentJourney,
                                 List<QueueTicket> assignedQueue, List<QueueTicket> departmentQueue,
                                 CounterStats stats) {
    }

    public record DepartmentLoad(Long departmentId, String code, String name, String location, int waiting,
                                 int called, int inService, int openCounters, int pausedCounters,
                                 int totalCounters, long longestWaitMinutes, double avgServiceMinutes,
                                 int estimatedClearMinutes, int slaBreaches, String loadLevel) {
    }

    public record DisplayCall(String tokenNumber, String counterName, StageStatus status, LocalDateTime calledAt) {
    }

    public record DisplayDepartment(Long id, String code, String name, String location,
                                    List<DisplayCall> nowServing, List<String> upNext, int waiting,
                                    int estimatedWaitMinutes) {
    }

    public record DisplayBoard(LocalDateTime generatedAt, List<DisplayDepartment> departments) {
    }
}
