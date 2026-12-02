package com.queueflow.dto;

import com.queueflow.domain.AuditLog;
import com.queueflow.domain.Notification;
import com.queueflow.domain.NotificationType;

import java.time.LocalDateTime;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(Long id, NotificationType type, String title, String message,
                                       Long journeyId, boolean read, LocalDateTime createdAt) {
        public static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getJourneyId(),
                    n.isRead(), n.getCreatedAt());
        }
    }

    public record UnreadCount(long unread) {
    }

    public record AuditLogResponse(Long id, Long actorId, String actorName, String action, String entityType,
                                   Long entityId, String details, LocalDateTime createdAt) {
        public static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(a.getId(), a.getActorId(), a.getActorName(), a.getAction(),
                    a.getEntityType(), a.getEntityId(), a.getDetails(), a.getCreatedAt());
        }
    }
}
