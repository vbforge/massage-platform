package com.vbforge.massage.reservation;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "salon_id", nullable = false, updatable = false)
    private Long salonId;

    @Column(name = "client_id", nullable = false, updatable = false)
    private Long clientId;

    @Column(name = "service_id", nullable = false, updatable = false)
    private Long serviceId;

    /** Local time of the salon. */
    @Column(name = "start_at", nullable = false, updatable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false, updatable = false)
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private ReservationStatus status = ReservationStatus.PENDING;

    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Reservation() {}

    public Reservation(Long salonId, Long clientId, Long serviceId,
                       LocalDateTime startAt, LocalDateTime endAt, String note) {
        this.salonId = salonId;
        this.clientId = clientId;
        this.serviceId = serviceId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.note = note;
        this.createdAt = LocalDateTime.now();
    }

    public void confirm() { this.status = ReservationStatus.CONFIRMED; }
    public void deny() { this.status = ReservationStatus.DENIED; }
    public void cancel() { this.status = ReservationStatus.CANCELLED; }

    public Long getId() { return id; }
    public Long getSalonId() { return salonId; }
    public Long getClientId() { return clientId; }
    public Long getServiceId() { return serviceId; }
    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public ReservationStatus getStatus() { return status; }
    public String getNote() { return note; }
}