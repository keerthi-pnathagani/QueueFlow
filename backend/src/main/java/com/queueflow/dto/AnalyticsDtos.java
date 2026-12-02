package com.queueflow.dto;

import java.time.LocalDate;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record Summary(long totalJourneys, long completedJourneys, long activeJourneys, long cancelledJourneys,
                          long expiredJourneys, double completionRate, long stagesServed, double avgWaitMinutes,
                          double avgServiceMinutes, double avgJourneyMinutes, double slaBreachRate,
                          long noShows, long walkIns, long online) {
    }

    public record HourlyPoint(int hour, long arrivals, long served) {
    }

    public record DailyPoint(LocalDate date, long journeys, long completed, double avgWaitMinutes) {
    }

    public record DepartmentPerformance(Long departmentId, String code, String name, long served,
                                        double avgWaitMinutes, long maxWaitMinutes, double avgServiceMinutes,
                                        double slaBreachRate, long noShows, long skipped) {
    }

    public record CounterPerformance(Long counterId, String counterName, String departmentName, long served,
                                     double avgServiceMinutes, long busyMinutes) {
    }

    public record StaffPerformance(Long userId, String name, String departmentName, long served,
                                   double avgServiceMinutes) {
    }

    public record WorkflowUsage(String workflowName, long journeys, long completed, double avgJourneyMinutes) {
    }

    public record Report(LocalDate from, LocalDate to, Summary summary, List<DailyPoint> daily,
                         List<HourlyPoint> hourly, List<DepartmentPerformance> departments,
                         List<CounterPerformance> counters, List<StaffPerformance> staff,
                         List<WorkflowUsage> workflows) {
    }
}
