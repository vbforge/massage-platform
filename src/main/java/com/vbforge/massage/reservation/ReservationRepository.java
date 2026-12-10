package com.vbforge.massage.reservation;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<ReservationStatus> ACTIVE = List.of(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);

    @Query("""
            select r from Reservation r
            where r.salonId = :salonId and r.status in :statuses
              and r.startAt < :rangeEnd and r.endAt > :rangeStart
            """)
    List<Reservation> findBetween(@Param("salonId") Long salonId,
                                  @Param("rangeStart") LocalDateTime rangeStart,
                                  @Param("rangeEnd") LocalDateTime rangeEnd,
                                  @Param("statuses") Collection<ReservationStatus> statuses);

    /** Pending and confirmed reservations that overlap the given range. */
    default List<Reservation> findActiveBetween(Long salonId, LocalDateTime rangeStart, LocalDateTime rangeEnd) {
        return findBetween(salonId, rangeStart, rangeEnd, ACTIVE);
    }

    /** Row locks for status changes, so an owner action and a client cancel cannot cross each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id and r.salonId = :salonId")
    Optional<Reservation> lockByIdAndSalonId(@Param("id") Long id, @Param("salonId") Long salonId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id and r.clientId = :clientId")
    Optional<Reservation> lockByIdAndClientId(@Param("id") Long id, @Param("clientId") Long clientId);

    long countByClientIdAndSalonIdAndStatus(Long clientId, Long salonId, ReservationStatus status);

    long countBySalonIdAndStatusAndStartAtAfter(Long salonId, ReservationStatus status, LocalDateTime after);

    List<Reservation> findTop200BySalonIdOrderByStartAtDesc(Long salonId);

    List<Reservation> findByClientIdOrderByStartAtDesc(Long clientId);
}