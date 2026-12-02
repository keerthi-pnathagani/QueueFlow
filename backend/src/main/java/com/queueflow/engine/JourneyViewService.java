package com.queueflow.engine;

import com.queueflow.domain.*;
import com.queueflow.dto.JourneyDtos.JourneyResponse;
import com.queueflow.dto.JourneyDtos.JourneySummary;
import com.queueflow.dto.JourneyDtos.StageResponse;
import com.queueflow.repository.JourneyStageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Builds journey read models, including live queue positions and ETAs. */
@Service
public class JourneyViewService {

    private final JourneyStageRepository stages;
    private final QueueSnapshotFactory snapshots;
    private final EtaService eta;

    public JourneyViewService(JourneyStageRepository stages, QueueSnapshotFactory snapshots, EtaService eta) {
        this.stages = stages;
        this.snapshots = snapshots;
        this.eta = eta;
    }

    @Transactional(readOnly = true)
    public JourneyResponse toResponse(Journey j) {
        List<JourneyStage> list = stages.findByJourneyIdOrderByStepOrderAscIdAsc(j.getId());
        Map<Long, QueueSnapshot> snaps = new HashMap<>();
        List<StageResponse> stageViews = new ArrayList<>();
        int remaining = 0;
        Integer maxWait = 0;
        for (JourneyStage s : list) {
            Integer pos = null;
            Integer wait = null;
            if (s.getStatus() == StageStatus.WAITING) {
                QueueSnapshot snap = snaps.computeIfAbsent(s.getDepartment().getId(), snapshots::forDepartment);
                pos = snap.position(s);
                wait = snap.estimatedWait(s);
                if (wait != null) maxWait = Math.max(maxWait, wait);
            }
            if (!s.getStatus().isTerminal()) {
                remaining += (int) Math.round(eta.expectedServiceMinutes(s.getService()));
            }
            stageViews.add(toStage(s, pos, wait));
        }
        int satisfied = (int) list.stream().filter(s -> s.getStatus().isSatisfied()).count();
        int countable = (int) list.stream().filter(s -> s.getStatus() != StageStatus.CANCELLED).count();
        int progress = countable == 0 ? 0 : satisfied * 100 / countable;
        boolean open = j.getStatus() == JourneyStatus.ACTIVE;
        User c = j.getCustomer();
        return new JourneyResponse(j.getId(), j.getReferenceNo(), c.getId(), c.getFullName(), c.getPhone(),
                j.getWorkflow() != null ? j.getWorkflow().getId() : null, j.getWorkflowName(), j.getStatus(),
                j.getPriority(), j.getChannel(), j.getNotes(), j.getCreatedAt(), j.getCompletedAt(),
                j.getCancelledAt(), j.getCancelReason(), progress, open ? remaining + maxWait : 0,
                open ? currentStage(stageViews) : null, stageViews);
    }

    public JourneySummary toSummary(Journey j, List<JourneyStage> journeyStages) {
        int satisfied = (int) journeyStages.stream().filter(s -> s.getStatus().isSatisfied()).count();
        int countable = (int) journeyStages.stream().filter(s -> s.getStatus() != StageStatus.CANCELLED).count();
        String location = null;
        if (j.getStatus() == JourneyStatus.ACTIVE) {
            location = journeyStages.stream()
                    .filter(s -> !s.getStatus().isTerminal() && s.getStatus() != StageStatus.LOCKED)
                    .min(Comparator.comparingInt(s -> rank(s.getStatus())))
                    .map(s -> s.getDepartment().getName() + " · " + s.getTokenNumber() + " (" + s.getStatus() + ")")
                    .orElse(null);
        }
        User c = j.getCustomer();
        return new JourneySummary(j.getId(), j.getReferenceNo(), c.getFullName(), c.getPhone(), j.getWorkflowName(),
                j.getStatus(), j.getPriority(), j.getChannel(), countable == 0 ? 0 : satisfied * 100 / countable,
                location, j.getCreatedAt(), j.getCompletedAt());
    }

    public static StageResponse toStage(JourneyStage s, Integer position, Integer estimatedWait) {
        Department d = s.getDepartment();
        return new StageResponse(s.getId(), s.getJourney().getId(), s.getStepOrder(), s.getService().getId(),
                s.getService().getName(), d.getId(), d.getCode(), d.getName(), d.getLocation(), s.getStatus(),
                s.getTokenNumber(), s.getCounter() != null ? s.getCounter().getId() : null,
                s.getCounter() != null ? s.getCounter().getName() : null,
                s.getServedBy() != null ? s.getServedBy().getFullName() : null,
                s.getQueuedAt(), s.getCalledAt(), s.getStartedAt(), s.getCompletedAt(), s.getRecallCount(),
                s.getNotes(), s.getStatusReason(),
                s.getPrerequisites().stream().map(JourneyStage::getId).sorted().toList(),
                s.getReferredFrom() != null, position, estimatedWait);
    }

    /** The stage the customer should care about right now: at a counter > waiting (soonest) > no-show. */
    private static StageResponse currentStage(List<StageResponse> stages) {
        return stages.stream()
                .filter(s -> rank(s.status()) < 9)
                .min(Comparator.<StageResponse>comparingInt(s -> rank(s.status()))
                        .thenComparing(s -> s.estimatedWaitMinutes() == null ? Integer.MAX_VALUE : s.estimatedWaitMinutes()))
                .orElse(null);
    }

    private static int rank(StageStatus status) {
        return switch (status) {
            case CALLED -> 0;
            case IN_SERVICE -> 1;
            case WAITING -> 2;
            case NO_SHOW -> 3;
            default -> 9;
        };
    }
}
