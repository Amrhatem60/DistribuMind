package com.distribumind.modules.notifications.domain.model;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 60)
    private String type;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(length = 120)
    private String title;

    @Column(nullable = false, length = 12)
    private String priority = "NORMAL";

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {}

    public Notification(UUID userId, String type, String message) {
        this.userId = userId;
        this.type = type;
        this.message = message;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public void markRead() { read = true; }
    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public String getTitle() { return title; }
    public String getPriority() { return priority; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
}
