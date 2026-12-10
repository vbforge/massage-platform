package com.vbforge.massage.catalog;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false, updatable = false)
    private Long clientId;

    @Column(name = "salon_id", nullable = false, updatable = false)
    private Long salonId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Subscription() {}

    public Subscription(Long clientId, Long salonId) {
        this.clientId = clientId;
        this.salonId = salonId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getSalonId() { return salonId; }
}