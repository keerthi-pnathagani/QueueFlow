package com.queueflow.realtime;

import com.queueflow.dto.NotificationDtos.NotificationResponse;

import java.util.Set;

/** Domain events published inside transactions and pushed to WebSocket clients after commit. */
public final class RealtimeEvents {

    private RealtimeEvents() {
    }

    /** Queues of these departments changed (ticket activated, called, completed, moved...). */
    public record QueueChanged(Set<Long> departmentIds, Long journeyId) {
    }

    /** A personal notification for one user. */
    public record UserNotification(Long userId, NotificationResponse notification) {
    }
}
