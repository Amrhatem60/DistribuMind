package com.distribumind.modules.customers.domain.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false, length = 180)
    private String name;
    @Column(name = "contact_name", length = 150)
    private String contactName;
    @Column(length = 30)
    private String phone;
    @Column(length = 180)
    private String email;
    @Column(columnDefinition = "text")
    private String address;
    @Column(name = "credit_limit", nullable = false, precision = 14, scale = 2)
    private BigDecimal creditLimit;
    @Column(name = "payment_terms_days", nullable = false)
    private int paymentTermsDays = 30;
    @Column(name = "sales_rep_id")
    private UUID salesRepId;
    @Column(name = "is_active", nullable = false)
    private boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Customer() {}

    public Customer(String code, String name, String contactName, String phone, String email,
                    String address, BigDecimal creditLimit, int paymentTermsDays, UUID salesRepId) {
        this.code = code;
        this.name = name;
        this.contactName = contactName;
        this.phone = phone;
        this.email = email;
        this.address = address;
        this.creditLimit = creditLimit;
        this.paymentTermsDays = paymentTermsDays;
        this.salesRepId = salesRepId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void update(String name, String contactName, String phone, String email, String address,
                       BigDecimal creditLimit, int paymentTermsDays, UUID salesRepId) {
        this.name = name;
        this.contactName = contactName;
        this.phone = phone;
        this.email = email;
        this.address = address;
        this.creditLimit = creditLimit;
        this.paymentTermsDays = paymentTermsDays;
        this.salesRepId = salesRepId;
    }

    public void setActive(boolean active) { this.active = active; }
    public void setCreditLimit(BigDecimal creditLimit) { this.creditLimit = creditLimit; }
    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getContactName() { return contactName; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getAddress() { return address; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public int getPaymentTermsDays() { return paymentTermsDays; }
    public UUID getSalesRepId() { return salesRepId; }
    public boolean isActive() { return active; }
}
