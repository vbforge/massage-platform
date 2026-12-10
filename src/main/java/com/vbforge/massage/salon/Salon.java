package com.vbforge.massage.salon;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "salons")
public class Salon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, unique = true, updatable = false)
    private Long ownerId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String city;

    private String description;

    private String phone;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Salon() {}

    public Salon(Long ownerId, String name, String city, String phone) {
        this.ownerId = ownerId;
        this.name = name;
        this.city = city;
        this.phone = phone;
        this.createdAt = LocalDateTime.now();
    }

    public void update(String name, String city, String phone, String description) {
        this.name = name;
        this.city = city;
        this.phone = phone;
        this.description = description;
    }

    public Long getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getDescription() { return description; }
    public String getPhone() { return phone; }
}