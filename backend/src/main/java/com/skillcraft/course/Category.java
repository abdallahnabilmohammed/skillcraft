package com.skillcraft.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categories", schema = "dbo")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "slug", nullable = false, length = 80, unique = true)
    private String slug;

    @Column(name = "name", nullable = false, length = 100, unique = true)
    private String name;

    @Column(name = "description", nullable = false, length = 400)
    private String description;

    @Column(name = "display_order", nullable = false, unique = true)
    private short displayOrder;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    protected Category() {
    }

    public Category(String slug, String name, String description, short displayOrder, boolean active) {
        this.slug = slug;
        this.name = name;
        this.description = description;
        this.displayOrder = displayOrder;
        this.active = active;
    }

    public Integer getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public short getDisplayOrder() { return displayOrder; }
    public boolean isActive() { return active; }
}
