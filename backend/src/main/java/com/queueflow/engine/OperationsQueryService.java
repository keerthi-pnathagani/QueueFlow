package com.queueflow.engine;

import com.queueflow.domain.*;
import com.queueflow.dto.QueueDtos.*;
import com.queueflow.repository.DepartmentRepository;
import com.queueflow.repository.JourneyStageRepository;
import com.queueflow.repository.ServiceCounterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Stream;

/** Read models for live operations monitoring and the public display board. */
@Service
@Transactional(readOnly = true)
public class OperationsQueryService {

    private final DepartmentRepository departments;
    private final ServiceCounterRepository counters;
    private final JourneyStageRepository stages;
    private final QueueSnapshotFactory snapshots;
    private final EtaService eta;

    public OperationsQueryService(DepartmentRepository departments, ServiceCounterRepository counters,
                                  JourneyStageRepository stages, QueueSnapshotFactory snapshots, EtaService eta) {
        this.departments = departments;
        this.counters = counters;
        this.stages = stages;
        this.snapshots = snapshots;
        this.eta = eta;
    }

    /** Load of every active department: queue length, counters, longest wait, SLA breaches, load level. */
    public List<DepartmentLoad> overview() {
        List<DepartmentLoad> result = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Department d : departments.findByActiveTrueOrderByNameAsc()) {
            QueueSnapshot snap = snapshots.forDepartment(d.getId());
            int called = (int) snap.active().stream().filter(s -> s.getStatus() == StageStatus.CALLED).count();
            int inService = snap.active().size() - called;
            long longest = snap.waiting().stream()
                    .mapToLong(s -> Duration.between(s.getQueuedAt(), now).toMinutes()).max().orElse(0);
            int breaches = (int) snap.waiting().stream()
                    .filter(s -> Duration.between(s.getQueuedAt(), now).toMinutes() > s.getService().getTargetWaitMinutes())
                    .count();
            int paused = (int) counters.countByDepartmentIdAndStatus(d.getId(), CounterStatus.PAUSED);
            int total = (int) counters.countByDepartmentId(d.getId());
            Double observed = eta.observedDepartmentAverage(d.getId());
            result.add(new DepartmentLoad(d.getId(), d.getCode(), d.getName(), d.getLocation(), snap.waiting().size(),
                    called, inService, snap.openCounters(), paused, total, longest,
                    observed == null ? 0 : Math.round(observed * 10) / 10.0, snap.estimatedClearMinutes(), breaches,
                    loadLevel(snap.waiting().size(), snap.openCounters())));
        }
        return result;
    }

    /** Waiting and active tickets of one department. */
    public List<QueueTicket> departmentQueue(Long departmentId) {
        QueueSnapshot snap = snapshots.forDepartment(departmentId);
        Set<Long> busy = stages.findBusyCustomerIds();
        return Stream.concat(snap.active().stream(), snap.waiting().stream())
                .map(s -> snap.toTicket(s, busy)).toList();
    }

    /** Public lobby screen: who is being served where, and who is next. No personal data. */
    public DisplayBoard displayBoard(Long departmentId) {
        List<DisplayDepartment> list = new ArrayList<>();
        for (Department d : departments.findByActiveTrueOrderByNameAsc()) {
            if (departmentId != null && !departmentId.equals(d.getId())) {
                continue;
            }
            QueueSnapshot snap = snapshots.forDepartment(d.getId());
            List<DisplayCall> serving = snap.active().stream()
                    .sorted(Comparator.comparing(JourneyStage::getCalledAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(8)
                    .map(s -> new DisplayCall(s.getTokenNumber(), s.getCounter() != null ? s.getCounter().getName() : "-",
                            s.getStatus(), s.getCalledAt()))
                    .toList();
            List<String> next = snap.waiting().stream().limit(8).map(JourneyStage::getTokenNumber).toList();
            list.add(new DisplayDepartment(d.getId(), d.getCode(), d.getName(), d.getLocation(), serving, next,
                    snap.waiting().size(), snap.estimatedClearMinutes()));
        }
        return new DisplayBoard(LocalDateTime.now(), list);
    }

    static String loadLevel(int waiting, int openCounters) {
        if (waiting == 0) return "IDLE";
        if (openCounters == 0) return "CRITICAL";
        double perCounter = waiting / (double) openCounters;
        if (perCounter <= 2) return "LOW";
        if (perCounter <= 5) return "MEDIUM";
        return "HIGH";
    }
}
