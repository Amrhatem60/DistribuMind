package com.distribumind.modules.suppliers.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "suppliers")
public class Supplier {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false, length = 160) private String name;
    @Column(name = "contact_person", length = 120) private String contactPerson;
    @Column(length = 160) private String email;
    @Column(length = 40) private String phone;
    @Column(length = 500) private String address;
    @Column(name = "tax_number", length = 80, unique = true) private String taxNumber;
    @Column(nullable = false) private boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Supplier() {}
    public Supplier(String name, String contactPerson, String email, String phone, String address, String taxNumber) {
        this.name=name; this.contactPerson=contactPerson; this.email=email; this.phone=phone; this.address=address; this.taxNumber=taxNumber;
    }
    @PrePersist void onCreate(){createdAt=Instant.now(); updatedAt=createdAt;}
    @PreUpdate void onUpdate(){updatedAt=Instant.now();}
    public void update(String name,String contactPerson,String email,String phone,String address,String taxNumber){
        this.name=name; this.contactPerson=contactPerson; this.email=email; this.phone=phone; this.address=address; this.taxNumber=taxNumber;
    }
    public void setActive(boolean active){this.active=active;}
    public UUID getId(){return id;} public String getName(){return name;} public String getContactPerson(){return contactPerson;}
    public String getEmail(){return email;} public String getPhone(){return phone;} public String getAddress(){return address;}
    public String getTaxNumber(){return taxNumber;} public boolean isActive(){return active;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
