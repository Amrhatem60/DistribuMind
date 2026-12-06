package com.distribumind.modules.delivery.application.service;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.delivery.infrastructure.persistence.VehicleRepository;
import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleRequest;
import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VehicleService {
    private final VehicleRepository vehicles;
    private final AuditService audit;
    private final CurrentUserFacade currentUser;

    public VehicleService(VehicleRepository vehicles, AuditService audit, CurrentUserFacade currentUser) {
        this.vehicles = vehicles;
        this.audit = audit;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> list() { return vehicles.findAll(); }

    @Transactional
    public VehicleResponse create(VehicleRequest request) {
        VehicleResponse created = vehicles.create(request);
        audit.record(currentUser.currentUserId().orElse(null), "VEHICLE_CREATED", "VEHICLE",
                created.id().toString(), "Vehicle " + created.registrationNumber() + " created");
        return created;
    }

    @Transactional
    public VehicleResponse update(UUID id, VehicleRequest request) {
        VehicleResponse updated = vehicles.update(id, request);
        audit.record(currentUser.currentUserId().orElse(null), "VEHICLE_UPDATED", "VEHICLE",
                updated.id().toString(), "Vehicle " + updated.registrationNumber() + " updated");
        return updated;
    }
}
