package com.queueflow.engine;

import com.queueflow.domain.ServiceCounter;
import com.queueflow.domain.ServiceOffering;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AllocationPickTest {

    private static ServiceOffering service(long id) {
        ServiceOffering s = new ServiceOffering();
        s.setId(id);
        return s;
    }

    private static ServiceCounter counter(long id, ServiceOffering... restrictedTo) {
        ServiceCounter c = new ServiceCounter();
        c.setId(id);
        c.getServices().addAll(List.of(restrictedTo));
        return c;
    }

    @Test
    void picksLeastLoadedCounter() {
        ServiceOffering svc = service(1);
        List<ServiceCounter> open = List.of(counter(10), counter(11), counter(12));
        ServiceCounter chosen = AllocationService.pick(svc, open, Map.of(10L, 30.0, 11L, 5.0, 12L, 12.0), Map.of());
        assertThat(chosen.getId()).isEqualTo(11L);
    }

    @Test
    void breaksTiesByFewestServedToday() {
        ServiceOffering svc = service(1);
        List<ServiceCounter> open = List.of(counter(10), counter(11));
        ServiceCounter chosen = AllocationService.pick(svc, open, Map.of(10L, 0.0, 11L, 0.0), Map.of(10L, 9L, 11L, 2L));
        assertThat(chosen.getId()).isEqualTo(11L);
    }

    @Test
    void skipsCountersThatCannotServeTheService() {
        ServiceOffering xray = service(1);
        ServiceOffering usg = service(2);
        List<ServiceCounter> open = List.of(counter(10, usg), counter(11, xray));
        ServiceCounter chosen = AllocationService.pick(xray, open, Map.of(10L, 0.0, 11L, 50.0), Map.of());
        assertThat(chosen.getId()).isEqualTo(11L);
    }

    @Test
    void returnsNullWhenNoCounterCanServe() {
        assertThat(AllocationService.pick(service(1), List.of(), Map.of(), Map.of())).isNull();
    }
}
