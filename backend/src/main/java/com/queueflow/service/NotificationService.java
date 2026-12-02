package com.queueflow.service;

import com.queueflow.common.exception.Errors;
import com.queueflow.domain.Notification;
import com.queueflow.domain.NotificationType;
import com.queueflow.dto.NotificationDtos.NotificationResponse;
import com.queueflow.realtime.RealtimeEvents;
import com.queueflow.repository.NotificationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository repository;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    /** Stores an in-app notification and pushes it over WebSocket once the transaction commits. */
    @Transactional
    public void notify(Long userId, NotificationType type, String title, String message, Long journeyId) {
        Notification saved = repository.save(new Notification(userId, type, title, message, journeyId));
        events.publishEvent(new RealtimeEvents.UserNotification(userId, NotificationResponse.from(saved)));
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list(Long userId, int limit) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, Math.min(Math.max(limit, 1), 100)))
                .stream().map(NotificationResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return repository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        Notification n = repository.findById(notificationId)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> Errors.notFound("Notification", notificationId));
        n.setRead(true);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return repository.markAllRead(userId);
    }
}
