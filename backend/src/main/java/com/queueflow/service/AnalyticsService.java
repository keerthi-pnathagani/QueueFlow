package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.*;
import com.queueflow.dto.AnalyticsDtos.*;
import com.queueflow.repository.JourneyRepository;
import com.queueflow.repository.JourneyStageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Operational analytics computed from journeys and stages in a date range. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private static final int MAX_RANGE_DAYS = 92;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JourneyRepository journeys;
    private final JourneyStageRepository stages;

    public AnalyticsService(JourneyRepository journeys, JourneyStageRepository stages) {
        this.journeys = journeys;
        this.stages = stages;
    }

    public Report report(LocalDate from, LocalDate to) {
        validateRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<Journey> js = journeys.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end);
        List<JourneyStage> ss = stages.findQueuedBetween(start, end);
        List<JourneyStage> called = ss.stream().filter(s -> s.getCalledAt() != null).toList();
        List<JourneyStage> served = ss.stream()
                .filter(s -> s.getStatus() == StageStatus.COMPLETED && s.getStartedAt() != null).toList();

        long total = js.size();
        long completed = count(js, j -> j.getStatus() == JourneyStatus.COMPLETED);
        Summary summary = new Summary(total, completed,
                count(js, j -> j.getStatus() == JourneyStatus.ACTIVE),
                count(js, j -> j.getStatus() == JourneyStatus.CANCELLED),
                count(js, j -> j.getStatus() == JourneyStatus.EXPIRED),
                pct(completed, total), served.size(),
                avg(called, AnalyticsService::waitMinutes), avg(served, AnalyticsService::serviceMinutes),
                avg(js.stream().filter(j -> j.getCompletedAt() != null).toList(),
                        j -> minutes(j.getCreatedAt(), j.getCompletedAt())),
                pct(count(called, AnalyticsService::slaBreached), called.size()),
                count(ss, s -> s.getStatus() == StageStatus.NO_SHOW),
                count(js, j -> j.getChannel() == JourneyChannel.WALK_IN),
                count(js, j -> j.getChannel() == JourneyChannel.ONLINE));

        // daily trend
        Map<LocalDate, List<Journey>> jByDay = js.stream()
                .collect(Collectors.groupingBy(j -> j.getCreatedAt().toLocalDate()));
        Map<LocalDate, List<JourneyStage>> calledByDay = called.stream()
                .collect(Collectors.groupingBy(s -> s.getQueuedAt().toLocalDate()));
        List<DailyPoint> daily = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<Journey> dayJ = jByDay.getOrDefault(d, List.of());
            daily.add(new DailyPoint(d, dayJ.size(), count(dayJ, j -> j.getStatus() == JourneyStatus.COMPLETED),
                    avg(calledByDay.getOrDefault(d, List.of()), AnalyticsService::waitMinutes)));
        }

        // hourly profile
        long[] arrivals = new long[24];
        long[] servedPerHour = new long[24];
        js.forEach(j -> arrivals[j.getCreatedAt().getHour()]++);
        served.forEach(s -> servedPerHour[s.getCompletedAt().getHour()]++);
        List<HourlyPoint> hourly = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            hourly.add(new HourlyPoint(h, arrivals[h], servedPerHour[h]));
        }

        // per department
        List<DepartmentPerformance> depts = ss.stream()
                .collect(Collectors.groupingBy(JourneyStage::getDepartment, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream().map(e -> {
                    Department d = e.getKey();
                    List<JourneyStage> l = e.getValue();
                    List<JourneyStage> c = l.stream().filter(s -> s.getCalledAt() != null).toList();
                    List<JourneyStage> done = l.stream()
                            .filter(s -> s.getStatus() == StageStatus.COMPLETED && s.getStartedAt() != null).toList();
                    return new DepartmentPerformance(d.getId(), d.getCode(), d.getName(), done.size(),
                            avg(c, AnalyticsService::waitMinutes),
                            c.stream().mapToLong(s -> (long) waitMinutes(s)).max().orElse(0),
                            avg(done, AnalyticsService::serviceMinutes),
                            pct(count(c, AnalyticsService::slaBreached), c.size()),
                            count(l, s -> s.getStatus() == StageStatus.NO_SHOW),
                            count(l, s -> s.getStatus() == StageStatus.SKIPPED));
                })
                .sorted(Comparator.comparing(DepartmentPerformance::name)).toList();

        // per counter
        List<CounterPerformance> counterPerf = served.stream().filter(s -> s.getCounter() != null)
                .collect(Collectors.groupingBy(JourneyStage::getCounter))
                .entrySet().stream().map(e -> new CounterPerformance(e.getKey().getId(), e.getKey().getName(),
                        e.getValue().get(0).getDepartment().getName(), e.getValue().size(),
                        avg(e.getValue(), AnalyticsService::serviceMinutes),
                        Math.round(e.getValue().stream().mapToDouble(AnalyticsService::serviceMinutes).sum())))
                .sorted(Comparator.comparing(CounterPerformance::departmentName)
                        .thenComparing(CounterPerformance::counterName))
                .toList();

        // per staff member
        List<StaffPerformance> staff = served.stream().filter(s -> s.getServedBy() != null)
                .collect(Collectors.groupingBy(JourneyStage::getServedBy))
                .entrySet().stream().map(e -> new StaffPerformance(e.getKey().getId(), e.getKey().getFullName(),
                        e.getValue().get(0).getDepartment().getName(), e.getValue().size(),
                        avg(e.getValue(), AnalyticsService::serviceMinutes)))
                .sorted(Comparator.comparingLong(StaffPerformance::served).reversed()).toList();

        // per workflow
        List<WorkflowUsage> workflows = js.stream()
                .collect(Collectors.groupingBy(Journey::getWorkflowName))
                .entrySet().stream().map(e -> new WorkflowUsage(e.getKey(), e.getValue().size(),
                        count(e.getValue(), j -> j.getStatus() == JourneyStatus.COMPLETED),
                        avg(e.getValue().stream().filter(j -> j.getCompletedAt() != null).toList(),
                                j -> minutes(j.getCreatedAt(), j.getCompletedAt()))))
                .sorted(Comparator.comparingLong(WorkflowUsage::journeys).reversed()).toList();

        return new Report(from, to, summary, daily, hourly, depts, counterPerf, staff, workflows);
    }

    /** Stage-level CSV export for offline analysis. */
    public String exportCsv(LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<JourneyStage> ss = stages.findQueuedBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        StringBuilder sb = new StringBuilder(
                "reference,customer,workflow,priority,channel,department,service,token,counter,served_by,status,"
                        + "queued_at,called_at,started_at,completed_at,wait_minutes,service_minutes\n");
        ss.stream().sorted(Comparator.comparing(JourneyStage::getQueuedAt)).forEach(s -> {
            Journey j = s.getJourney();
            sb.append(String.join(",",
                    csv(j.getReferenceNo()), csv(j.getCustomer().getFullName()), csv(j.getWorkflowName()),
                    j.getPriority().name(), j.getChannel().name(), csv(s.getDepartment().getName()),
                    csv(s.getService().getName()), csv(s.getTokenNumber()),
                    csv(s.getCounter() != null ? s.getCounter().getName() : ""),
                    csv(s.getServedBy() != null ? s.getServedBy().getFullName() : ""), s.getStatus().name(),
                    ts(s.getQueuedAt()), ts(s.getCalledAt()), ts(s.getStartedAt()), ts(s.getCompletedAt()),
                    s.getCalledAt() != null ? String.valueOf(Math.round(waitMinutes(s))) : "",
                    s.getCompletedAt() != null && s.getStartedAt() != null
                            ? String.valueOf(Math.round(serviceMinutes(s)))
                            : ""))
                    .append('\n');
        });
        return sb.toString();
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw Errors.badRequest("INVALID_RANGE", "'from' must be on or before 'to'");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw Errors.badRequest("RANGE_TOO_LARGE", "Date range is limited to " + MAX_RANGE_DAYS + " days");
        }
    }

    private static double waitMinutes(JourneyStage s) {
        return minutes(s.getQueuedAt(), s.getCalledAt());
    }

    private static double serviceMinutes(JourneyStage s) {
        return minutes(s.getStartedAt(), s.getCompletedAt());
    }

    private static boolean slaBreached(JourneyStage s) {
        return waitMinutes(s) > s.getService().getTargetWaitMinutes();
    }

    private static double minutes(LocalDateTime a, LocalDateTime b) {
        return Duration.between(a, b).toSeconds() / 60.0;
    }

    private static <T> long count(Collection<T> items, Predicate<T> p) {
        return items.stream().filter(p).count();
    }

    private static <T> double avg(Collection<T> items, Function<T, Double> f) {
        return round1(items.stream().mapToDouble(f::apply).average().orElse(0));
    }

    private static double pct(long part, long whole) {
        return whole == 0 ? 0 : round1(part * 100.0 / whole);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static String ts(LocalDateTime t) {
        return t == null ? "" : t.format(TS);
    }

    private static String csv(String v) {
        if (v == null)
            return "";
        // neutralise spreadsheet formula injection and quote when needed
        String s = !v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 ? "'" + v : v;
        return s.contains(",") || s.contains("\"") || s.contains("\n") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
