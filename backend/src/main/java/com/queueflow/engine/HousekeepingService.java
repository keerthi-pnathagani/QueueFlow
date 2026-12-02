package com.queueflow.engine;

import com.queueflow.domain.CounterStatus;
import com.queueflow.domain.Journey;
import com.queueflow.domain.JourneyStatus;
import com.queueflow.domain.ServiceCounter;
import com.queueflow.repository.JourneyRepository;
import com.queueflow.repository.ServiceCounterRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

/**
 * End-of-day housekeeping: journeys left unfinished on previous days are expired and counters still open from a
 * previous day are closed, so each day starts with clean queues. Runs nightly and once at startup.
 */
@Service
public class HousekeepingService {

    private static final Logger log = LoggerFactory.getLogger(HousekeepingService.class);

    private final JourneyRepository journeys;
    private final ServiceCounterRepository counters;
    private final OrchestrationEngine engine;
    private final TransactionTemplate tx;

    public HousekeepingService(JourneyRepository journeys, ServiceCounterRepository counters, OrchestrationEngine engine,
                               PlatformTransactionManager txManager) {
        this.journeys = journeys;
        this.counters = counters;
        this.engine = engine;
        this.tx = new TransactionTemplate(txManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        // self-invocation bypasses the @Transactional proxy, so open the transaction explicitly
        tx.executeWithoutResult(status -> runDailyCleanup());
    }

    @Scheduled(cron = "${queueflow.engine.cleanup-cron:0 5 0 * * *}")
    @Transactional
    public void runDailyCleanup() {
        var startOfToday = LocalDate.now().atStartOfDay();
        List<Journey> stale = journeys.findByStatusAndCreatedAtBefore(JourneyStatus.ACTIVE, startOfToday);
        stale.forEach(j -> engine.terminate(j, JourneyStatus.EXPIRED, "Not completed by end of day"));

        int closed = 0;
        for (ServiceCounter c : counters.findAll()) {
            if (c.getStatus() != CounterStatus.CLOSED && c.getStatusChangedAt() != null
                    && c.getStatusChangedAt().isBefore(startOfToday)) {
                c.setStatus(CounterStatus.CLOSED);
                c.setOperator(null);
                closed++;
            }
        }
        if (!stale.isEmpty() || closed > 0) {
            log.info("Daily cleanup: expired {} journeys, closed {} counters", stale.size(), closed);
        }
    }
}
