package com.distribumind.modules.auth.api;

import java.util.List;
import java.util.UUID;

public interface DeliveryDrivers {
    List<DriverIdentity> activeDrivers();

    record DriverIdentity(UUID id, String name) {}
}
