// package com.distribumind.modules.catalog.domain.model;

// import jakarta.persistence.*;
// import java.util.UUID;

// @Entity
// @Table(name="categories", uniqueConstraints=@UniqueConstraint(name="uk_categories_name_parent", columnNames={"name","parent_id"}))
// public class Category {
//     @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
//     @Column(nullable=false, length=100) private String name;
//     @Column(length=500) private String description;
//     @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="parent_id", foreignKey=@ForeignKey(name="fk_categories_parent")) private Category parent;
//     @Column(nullable=false) private boolean active=true;
//     protected Category(){}
//     public Category(String name,String description,Category parent){this.name=name;this.description=description;this.parent=parent;}
//     public UUID getId(){return id;} public String getName(){return name;} public String getDescription(){return description;} public Category getParent(){return parent;} public boolean isActive(){return active;}
//     public void update(String name,String description,Category parent){this.name=name;this.description=description;this.parent=parent;}
//     public void setActive(boolean active){this.active=active;}
// }








package com.distribumind.modules.catalog.domain.model;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "categories")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    @Column(nullable = false)
    private boolean active = true;

    protected Category() {
    }

    public Category(
            String name,
            String description,
            Category parent
    ) {
        this.name = normalizeName(name);
        this.description = description;
        this.parent = parent;
    }

    public void update(
            String name,
            String description,
            Category parent
    ) {
        this.name = normalizeName(name);
        this.description = description;
        this.parent = parent;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    private String normalizeName(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Category name cannot be empty"
            );
        }

        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getParent() {
        return parent;
    }

    public boolean isActive() {
        return active;
    }
}
