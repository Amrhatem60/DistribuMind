package com.distribumind.modules.warehouses.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "warehouses", indexes = @Index(name = "ix_warehouses_active", columnList = "active"))
public class Warehouse {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(nullable = false, length = 250)
    private String address;
    @Column(length = 100)
    private String city;
    @Column(length = 1000)
    private String description;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name = "operational_active", nullable = false)
    private boolean operationalActive;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Warehouse() {}
    public Warehouse(String code, String name, String address, String city, String description) {
        this.code = code; this.name = name; this.address = address; this.city = city; this.description = description;
    }
    @PrePersist void onCreate() { createdAt = Instant.now(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    public void update(String name, String address, String city, String description) {
        this.name = name; this.address = address; this.city = city; this.description = description;
    }
    public void setActive(boolean active) {
        this.active = active;
        if (!active) operationalActive = false;
    }
    public boolean isOperationalActive() { return operationalActive; }
    public UUID getId() { return id; } public String getCode() { return code; }
    public String getName() { return name; } public String getAddress() { return address; }
    public String getCity() { return city; } public String getDescription() { return description; }
    public boolean isActive() { return active; } public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
