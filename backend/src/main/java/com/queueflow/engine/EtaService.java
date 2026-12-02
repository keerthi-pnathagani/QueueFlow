package com.queueflow.engine;

import com.queueflow.config.AppProperties;
import com.queueflow.domain.ServiceOffering;
import com.queueflow.repository.JourneyStageRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service-time estimates. Uses the department's rolling average from recent completed stages, so estimates
 * adapt to reality; falls back to the configured service time when there is too little history.
 */
@Service
public class EtaService {

    private static final int MIN_SAMPLES = 5;
    private static final long CACHE_MILLIS = 60_000;

    private final JourneyStageRepository stages;
    private final int lookbackDays;
    private final Map<Long, CachedAvg> cache = new ConcurrentHashMap<>();

    private record CachedAvg(Double minutes, long expiresAt) {
    }

    public EtaService(JourneyStageRepository stages, AppProperties props) {
        this.stages = stages;
        this.lookbackDays = Math.max(1, props.engine().etaLookbackDays());
    }

    /** Expected minutes to serve one customer for this service. */
    public double expectedServiceMinutes(ServiceOffering service) {
        Double observed = observedDepartmentAverage(service.getDepartment().getId());
        if (observed == null) {
            return service.getAvgServiceMinutes();
        }
        // Blend the observed department average with the configured service time: departments mix services
        // with different durations, and the configured value keeps that difference.
        return Math.max(1.0, 0.5 * observed + 0.5 * service.getAvgServiceMinutes());
    }

    /** Rolling average service minutes of the department, or null if there is not enough history. */
    public Double observedDepartmentAverage(Long departmentId) {
        long now = System.currentTimeMillis();
        CachedAvg cached = cache.get(departmentId);
        if (cached != null && cached.expiresAt() > now) {
            return cached.minutes();
        }
        List<Object[]> rows = stages.findServiceTimes(departmentId, LocalDateTime.now().minusDays(lookbackDays));
        Double avg = null;
        if (rows.size() >= MIN_SAMPLES) {
            avg = rows.stream()
                    .mapToDouble(r -> Duration.between((LocalDateTime) r[0], (LocalDateTime) r[1]).toSeconds() / 60.0)
                    .average().orElse(0);
        }
        cache.put(departmentId, new CachedAvg(avg, now + CACHE_MILLIS));
        return avg;
    }

    public void invalidate(Long departmentId) {
        cache.remove(departmentId);
    }
}
