package com.distribumind.modules.auth.api;

import java.util.Optional;
import java.util.UUID;

public interface CurrentUserFacade {
    Optional<UUID> currentUserId();
}
