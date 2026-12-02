package com.queueflow.engine;

import com.queueflow.domain.*;
import com.queueflow.dto.QueueDtos.QueueTicket;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Point-in-time view of one department's queue, used to compute positions and ETAs consistently.
 * <p>
 * A ticket assigned to a counter is in that counter's lane; an unassigned ticket is in the department pool and
 * is served by whichever counter frees up first.
 */
public final class QueueSnapshot {

    private final Long departmentId;
    private final List<JourneyStage> waiting;
    private final List<JourneyStage> active;
    private final int openCounters;
    private final EtaService eta;
    private final Set<Long> busyCounterIds = new HashSet<>();

    public QueueSnapshot(Long departmentId, List<JourneyStage> waiting, List<JourneyStage> active, int openCounters,
                         EtaService eta) {
        this.departmentId = departmentId;
        this.waiting = waiting;
        this.active = active;
        this.openCounters = openCounters;
        this.eta = eta;
        active.forEach(s -> {
            if (s.getCounter() != null) busyCounterIds.add(s.getCounter().getId());
        });
    }

    public Long departmentId() {
        return departmentId;
    }

    public List<JourneyStage> waiting() {
        return waiting;
    }

    public List<JourneyStage> active() {
        return active;
    }

    public int openCounters() {
        return openCounters;
    }

    /** 1-based position of the stage in its lane, or null if it is not waiting. */
    public Integer position(JourneyStage stage) {
        int pos = 0;
        for (JourneyStage w : waiting) {
            if (sameLane(w, stage)) {
                pos++;
            }
            if (w.getId().equals(stage.getId())) {
                return pos;
            }
        }
        return null;
    }

    /** Estimated minutes until the stage is called, or null if no counter is open to serve it. */
    public Integer estimatedWait(JourneyStage stage) {
        Integer pos = position(stage);
        if (pos == null) {
            return null;
        }
        double avg = eta.expectedServiceMinutes(stage.getService());
        if (stage.getCounter() != null) {
            boolean busy = busyCounterIds.contains(stage.getCounter().getId());
            return (int) Math.round((pos - 1) * avg + (busy ? avg / 2 : 0));
        }
        if (openCounters == 0) {
            return null;
        }
        return (int) Math.round(Math.floor((pos - 1) / (double) openCounters) * avg + avg / 2);
    }

    /** Minutes needed to clear the whole department queue with the counters currently open. */
    public int estimatedClearMinutes() {
        if (waiting.isEmpty()) {
            return 0;
        }
        double total = waiting.stream().mapToDouble(s -> eta.expectedServiceMinutes(s.getService())).sum();
        return (int) Math.round(total / Math.max(1, openCounters));
    }

    public QueueTicket toTicket(JourneyStage s, Set<Long> busyCustomerIds) {
        Journey j = s.getJourney();
        User c = j.getCustomer();
        Integer pos = s.getStatus() == StageStatus.WAITING ? position(s) : null;
        long waited = s.getQueuedAt() == null ? 0
                : Duration.between(s.getQueuedAt(), s.getCalledAt() != null ? s.getCalledAt() : LocalDateTime.now()).toMinutes();
        boolean sla = waited > s.getService().getTargetWaitMinutes();
        return new QueueTicket(s.getId(), j.getId(), j.getReferenceNo(), s.getTokenNumber(), c.getId(), c.getFullName(),
                c.getPhone(), s.getService().getId(), s.getService().getName(), s.getStatus(), j.getPriority(),
                s.getQueuedAt(), waited, s.getCounter() != null ? s.getCounter().getId() : null,
                s.getCounter() != null ? s.getCounter().getName() : null, pos == null ? 0 : pos,
                s.getStatus() == StageStatus.WAITING && busyCustomerIds.contains(c.getId()), sla);
    }

    private static boolean sameLane(JourneyStage a, JourneyStage b) {
        if (b.getCounter() == null) {
            return true;
        }
        return a.getCounter() != null && a.getCounter().getId().equals(b.getCounter().getId());
    }
}
