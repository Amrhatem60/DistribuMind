// package com.distribumind.modules.catalog.domain.model;

// import jakarta.persistence.*;
// import java.util.UUID;

// @Entity
// @Table(name = "units", uniqueConstraints = @UniqueConstraint(name = "uk_units_code", columnNames = "code"))
// public class Unit {
//     @Id @GeneratedValue(strategy = GenerationType.UUID)
//     private UUID id;
//     @Column(nullable = false, length = 30, unique = true) private String code;
//     @Column(nullable = false, length = 80) private String name;
//     @Column(name = "allows_decimal", nullable = false) private boolean allowsDecimal;

//     protected Unit() {}
//     public Unit(String code, String name, boolean allowsDecimal) { this.code=code; this.name=name; this.allowsDecimal=allowsDecimal; }
//     public UUID getId(){return id;} public String getCode(){return code;} public String getName(){return name;} public boolean isAllowsDecimal(){return allowsDecimal;}
//     public void update(String name, boolean allowsDecimal){this.name=name; this.allowsDecimal=allowsDecimal;}
// }





package com.distribumind.modules.catalog.domain.model;

import jakarta.persistence.*;

import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "units")
public class Unit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 30, unique = true)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "allows_decimal", nullable = false)
    private boolean allowsDecimal;

    protected Unit() {
    }

    public Unit(
            String code,
            String name,
            boolean allowsDecimal
    ) {
        this.code = normalizeCode(code);
        this.name = normalizeName(name);
        this.allowsDecimal = allowsDecimal;
    }

    public void update(
            String name,
            boolean allowsDecimal
    ) {
        this.name = normalizeName(name);
        this.allowsDecimal = allowsDecimal;
    }

    private String normalizeCode(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Unit code cannot be empty"
            );
        }

        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeName(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Unit name cannot be empty"
            );
        }

        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isAllowsDecimal() {
        return allowsDecimal;
    }
}
