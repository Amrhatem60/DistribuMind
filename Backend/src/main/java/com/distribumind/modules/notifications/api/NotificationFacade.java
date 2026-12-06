package com.distribumind.modules.notifications.api;

import java.util.UUID;

public interface NotificationFacade {
    void notifyUser(UUID userId, String type, String message);
}