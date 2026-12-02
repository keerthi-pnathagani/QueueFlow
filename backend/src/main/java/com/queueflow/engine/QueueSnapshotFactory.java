package com.queueflow.engine;

import com.queueflow.domain.CounterStatus;
import com.queueflow.domain.JourneyStage;
import com.queueflow.domain.StageStatus;
import com.queueflow.repository.JourneyStageRepository;
import com.queueflow.repository.ServiceCounterRepository;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class QueueSnapshotFactory {

    private final JourneyStageRepository stages;
    private final ServiceCounterRepository counters;
    private final EtaService eta;

    public QueueSnapshotFactory(JourneyStageRepository stages, ServiceCounterRepository counters, EtaService eta) {
        this.stages = stages;
        this.counters = counters;
        this.eta = eta;
    }

    public QueueSnapshot forDepartment(Long departmentId) {
        List<JourneyStage> waiting = stages.findWaitingByDepartment(departmentId);
        List<JourneyStage> active = stages.findByDepartmentAndStatuses(departmentId, StageStatus.ACTIVE_AT_COUNTER);
        int open = (int) counters.countByDepartmentIdAndStatus(departmentId, CounterStatus.OPEN);
        return new QueueSnapshot(departmentId, waiting, active, open, eta);
    }
}
