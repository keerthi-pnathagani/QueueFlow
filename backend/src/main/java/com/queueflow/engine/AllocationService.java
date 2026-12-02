package com.queueflow.engine;

import com.queueflow.domain.*;
import com.queueflow.repository.JourneyStageRepository;
import com.queueflow.repository.ServiceCounterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * Load-based counter allocation.
 * <p>
 * A counter's <i>load</i> is the expected minutes of work ahead of it: the sum of expected service times of the
 * tickets assigned to it, plus half a service for a customer it is currently serving. A ticket goes to the open
 * counter (able to serve its service) with the lowest load; ties go to the counter that served fewer customers
 * today, then to the lowest id. All methods require the caller to hold the department lock.
 */
@Service
public class AllocationService {

    private final ServiceCounterRepository counters;
    private final JourneyStageRepository stages;
    private final EtaService eta;

    public AllocationService(ServiceCounterRepository counters, JourneyStageRepository stages, EtaService eta) {
        this.counters = counters;
        this.stages = stages;
        this.eta = eta;
    }

    /** Assigns a newly queued ticket to the best counter (or leaves it in the department pool if none is open). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assign(JourneyStage stage) {
        Long deptId = stage.getDepartment().getId();
        List<ServiceCounter> open = openCounters(deptId);
        Map<Long, Double> load = currentLoad(deptId, open, true);
        stage.setCounter(pick(stage.getService(), open, load, servedToday(open)));
    }

    /**
     * Redistributes every waiting ticket of the department across the open counters, in service order, so
     * queues stay balanced after a counter opens, pauses or closes.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rebalance(Long departmentId) {
        List<ServiceCounter> open = openCounters(departmentId);
        Map<Long, Double> load = currentLoad(departmentId, open, false);
        Map<Long, Long> served = servedToday(open);
        for (JourneyStage s : stages.findWaitingByDepartment(departmentId)) {
            ServiceCounter chosen = pick(s.getService(), open, load, served);
            s.setCounter(chosen);
            if (chosen != null) {
                load.merge(chosen.getId(), eta.expectedServiceMinutes(s.getService()), Double::sum);
            }
        }
    }

    List<ServiceCounter> openCounters(Long departmentId) {
        return counters.findByDepartmentIdAndActiveTrueAndStatusIn(departmentId, EnumSet.of(CounterStatus.OPEN));
    }

    /**
     * @param includeWaiting when false only the customers currently at the counter are counted (used by
     *                       rebalance, which re-adds waiting tickets itself)
     */
    private Map<Long, Double> currentLoad(Long departmentId, List<ServiceCounter> open, boolean includeWaiting) {
        Map<Long, Double> load = new HashMap<>();
        open.forEach(c -> load.put(c.getId(), 0.0));
        Set<StageStatus> statuses = includeWaiting
                ? EnumSet.of(StageStatus.WAITING, StageStatus.CALLED, StageStatus.IN_SERVICE)
                : StageStatus.ACTIVE_AT_COUNTER;
        for (JourneyStage s : stages.findByDepartmentAndStatuses(departmentId, statuses)) {
            if (s.getCounter() == null || !load.containsKey(s.getCounter().getId())) {
                continue;
            }
            double minutes = eta.expectedServiceMinutes(s.getService());
            load.merge(s.getCounter().getId(), s.getStatus() == StageStatus.WAITING ? minutes : minutes / 2, Double::sum);
        }
        return load;
    }

    private Map<Long, Long> servedToday(List<ServiceCounter> open) {
        Map<Long, Long> served = new HashMap<>();
        var since = LocalDate.now().atStartOfDay();
        open.forEach(c -> served.put(c.getId(),
                stages.countByCounterIdAndStatusAndCompletedAtGreaterThanEqual(c.getId(), StageStatus.COMPLETED, since)));
        return served;
    }

    static ServiceCounter pick(ServiceOffering service, List<ServiceCounter> open, Map<Long, Double> load,
                               Map<Long, Long> served) {
        return open.stream()
                .filter(c -> c.canServe(service))
                .min(Comparator.<ServiceCounter>comparingDouble(c -> load.getOrDefault(c.getId(), 0.0))
                        .thenComparingLong(c -> served.getOrDefault(c.getId(), 0L))
                        .thenComparing(ServiceCounter::getId))
                .orElse(null);
    }
}
