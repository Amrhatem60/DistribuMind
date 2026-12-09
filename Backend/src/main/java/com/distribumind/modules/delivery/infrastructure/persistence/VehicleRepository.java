package com.distribumind.modules.delivery.infrastructure.persistence;

import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleRequest;
import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleResponse;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VehicleRepository {
    private final JdbcTemplate jdbc;

    public VehicleRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<VehicleResponse> findAll() {
        return jdbc.query("""
                SELECT id, registration_number, capacity, capacity_unit, is_active, volume_capacity_m3
                FROM vehicles ORDER BY registration_number
                """, (rs, row) -> new VehicleResponse(
                rs.getObject("id", UUID.class), rs.getString("registration_number"),
                rs.getBigDecimal("capacity"), rs.getString("capacity_unit"), rs.getBoolean("is_active"), rs.getBigDecimal("volume_capacity_m3")));
    }

    public VehicleResponse create(VehicleRequest request) {
        try {
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO vehicles(id,registration_number,capacity,capacity_unit,is_active,volume_capacity_m3)
                    VALUES(?,?,?,?,?,?)
                    """, id, request.registrationNumber().trim(), request.capacity(),
                    request.capacityUnit().trim(), request.active() == null || request.active(), request.volumeCapacityM3());
            return findById(id);
        } catch (DataIntegrityViolationException error) {
            throw new ConflictException("A vehicle with this registration number already exists");
        }
    }

    public VehicleResponse update(UUID id, VehicleRequest request) {
        try {
            int changed = jdbc.update("""
                    UPDATE vehicles SET registration_number=?,capacity=?,capacity_unit=?,
                        is_active=COALESCE(?,is_active),volume_capacity_m3=?
                    WHERE id=?
                    """, request.registrationNumber().trim(), request.capacity(),
                    request.capacityUnit().trim(), request.active(), request.volumeCapacityM3(), id);
            if (changed == 0) throw new NotFoundException("Vehicle not found");
            return findById(id);
        } catch (DataIntegrityViolationException error) {
            throw new ConflictException("A vehicle with this registration number already exists");
        }
    }

    private VehicleResponse findById(UUID id) {
        return jdbc.query("""
                SELECT id, registration_number, capacity, capacity_unit, is_active, volume_capacity_m3
                FROM vehicles WHERE id=?
                """, rs -> {
            if (!rs.next()) throw new NotFoundException("Vehicle not found");
            return new VehicleResponse(rs.getObject("id", UUID.class), rs.getString("registration_number"),
                    rs.getBigDecimal("capacity"), rs.getString("capacity_unit"), rs.getBoolean("is_active"), rs.getBigDecimal("volume_capacity_m3"));
        }, id);
    }
}
