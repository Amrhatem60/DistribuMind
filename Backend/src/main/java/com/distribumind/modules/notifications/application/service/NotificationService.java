package com.distribumind.modules.notifications.application.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.notifications.api.NotificationFacade;
import com.distribumind.modules.notifications.domain.model.Notification;
import com.distribumind.modules.notifications.infrastructure.persistence.repository.NotificationRepository;
import com.distribumind.modules.notifications.presentation.dto.NotificationDtos.NotificationResponse;
import com.distribumind.shared.exception.NotFoundException;

@Service
@Transactional
public class NotificationService implements NotificationFacade {
    private final NotificationRepository notifications;
    private final CurrentUserFacade currentUser;

    public NotificationService(NotificationRepository notifications, CurrentUserFacade currentUser) {
        this.notifications = notifications;
        this.currentUser = currentUser;
    }

    @Override
    public void notifyUser(UUID userId, String type, String message) {
        if (userId == null || type == null || type.isBlank() || type.length() > 60
                || message == null || message.isBlank() || message.length() > 1000) {
            throw new IllegalArgumentException("Notification recipient, type and message are required and must fit their limits.");
        }
        notifications.save(new Notification(userId, type.trim(), message.trim()));
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(boolean unreadOnly, Pageable pageable) {
        UUID userId = requireCurrentUserId();
        Page<Notification> page = unreadOnly
                ? notifications.findByUserIdAndReadFalse(userId, pageable)
                : notifications.findByUserId(userId, pageable);
        return page.map(this::response);
    }

    public NotificationResponse markRead(UUID id) {
        Notification notification = notifications.findByIdAndUserId(id, requireCurrentUserId())
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        notification.markRead();
        return response(notification);
    }

    public int markAllRead() {
        return notifications.markAllRead(requireCurrentUserId());
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notifications.countByUserIdAndReadFalse(requireCurrentUserId());
    }

    private UUID requireCurrentUserId() {
        return currentUser.currentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user id is unavailable"));
    }

    private NotificationResponse response(Notification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(),
                notification.getMessage(), notification.isRead(), notification.getCreatedAt(),
                notification.getTitle(), notification.getPriority());
    }
}
