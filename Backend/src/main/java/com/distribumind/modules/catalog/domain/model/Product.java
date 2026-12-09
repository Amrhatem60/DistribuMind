// package com.distribumind.modules.catalog.domain.model;

// import jakarta.persistence.*;
// import java.math.BigDecimal;
// import java.util.UUID;

// @Entity
// @Table(name="products", uniqueConstraints=@UniqueConstraint(name="uk_products_sku",columnNames="sku"), indexes=@Index(name="ix_products_name",columnList="name"))
// public class Product {
//     @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
//     @Column(nullable=false,length=150) private String name;
//     @Column(nullable=false,length=60,unique=true) private String sku;
//     @Column(length=1000) private String description;
//     @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="category_id",nullable=false) private Category category;
//     @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="unit_id",nullable=false) private Unit unit;
//     @Column(nullable=false,length=20) private String status="ACTIVE";
//     @Column(precision=12,scale=3) private BigDecimal weight;
//     @Column(precision=12,scale=3) private BigDecimal volume;
//     protected Product(){}
//     public Product(String name,String sku,String description,Category category,Unit unit,BigDecimal weight,BigDecimal volume){this.name=name;this.sku=sku;this.description=description;this.category=category;this.unit=unit;this.weight=weight;this.volume=volume;}
//     public UUID getId(){return id;} public String getName(){return name;} public String getSku(){return sku;} public String getDescription(){return description;} public Category getCategory(){return category;} public Unit getUnit(){return unit;} public String getStatus(){return status;} public BigDecimal getWeight(){return weight;} public BigDecimal getVolume(){return volume;}
//     public void update(String name,String sku,String description,Category category,Unit unit,BigDecimal weight,BigDecimal volume){this.name=name;this.sku=sku;this.description=description;this.category=category;this.unit=unit;this.weight=weight;this.volume=volume;}
//     public void setStatus(String status){this.status=status;}
// }




package com.distribumind.modules.catalog.domain.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 60, unique = true)
    private String sku;

    @Column(length = 1000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(precision = 12, scale = 3)
    private BigDecimal weight;

    @Column(precision = 12, scale = 3)
    private BigDecimal volume;

    @Column(nullable = false)
    private boolean dispatchDimensionsVerified;

    protected Product() {
    }

    public Product(
            String name,
            String sku,
            String description,
            Category category,
            Unit unit,
            BigDecimal weight,
            BigDecimal volume
    ) {
        this.name = normalizeName(name);
        this.sku = normalizeSku(sku);
        this.description = description;
        this.category = category;
        this.unit = unit;
        this.weight = weight;
        this.volume = volume;
    }

    public void update(
            String name,
            String sku,
            String description,
            Category category,
            Unit unit,
            BigDecimal weight,
            BigDecimal volume
    ) {
        this.name = normalizeName(name);
        this.sku = normalizeSku(sku);
        this.description = description;
        this.category = category;
        this.unit = unit;
        this.weight = weight;
        this.volume = volume;
    }

    public void setStatus(String status) {

        if (!"ACTIVE".equals(status)
                && !"INACTIVE".equals(status)) {

            throw new IllegalArgumentException(
                    "Invalid product status"
            );
        }

        this.status = status;
    }

    private String normalizeName(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Product name cannot be empty"
            );
        }

        return value.trim();
    }

    private String normalizeSku(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Product SKU cannot be empty"
            );
        }

        return value.trim().toUpperCase(Locale.ROOT);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSku() {
        return sku;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public Unit getUnit() {
        return unit;
    }

    public String getStatus() {
        return status;
    }

    public void verifyDispatchDimensions(boolean verified) {
        if (verified && (weight == null || weight.signum() <= 0 || volume == null || volume.signum() <= 0)) {
            throw new com.distribumind.shared.exception.ConflictException(
                    "Enter positive verified weight in kg and volume in m3 per base unit");
        }
        dispatchDimensionsVerified = verified;
    }

    public boolean isDispatchDimensionsVerified() {
        return dispatchDimensionsVerified;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public BigDecimal getVolume() {
        return volume;
    }
}
