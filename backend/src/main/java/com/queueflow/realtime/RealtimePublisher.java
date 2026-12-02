package com.queueflow.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.Map;

/** Pushes committed changes to WebSocket subscribers. Runs only after the transaction commits. */
@Component
public class RealtimePublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final SimpMessagingTemplate messaging;

    public RealtimePublisher(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onQueueChanged(RealtimeEvents.QueueChanged event) {
        try {
            Object payload = Map.of(
                    "departmentIds", event.departmentIds(),
                    "journeyId", event.journeyId() == null ? 0L : event.journeyId(),
                    "at", LocalDateTime.now().toString());
            messaging.convertAndSend("/topic/queues", payload);
        } catch (RuntimeException e) {
            log.warn("Failed to broadcast queue change: {}", e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserNotification(RealtimeEvents.UserNotification event) {
        try {
            messaging.convertAndSendToUser(String.valueOf(event.userId()), "/queue/notifications", event.notification());
        } catch (RuntimeException e) {
            log.warn("Failed to push notification to user {}: {}", event.userId(), e.getMessage());
        }
    }
}
