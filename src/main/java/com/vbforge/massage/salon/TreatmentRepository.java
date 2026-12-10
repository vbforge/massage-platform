package com.vbforge.massage.salon;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface TreatmentRepository extends JpaRepository<Treatment, Long> {

    List<Treatment> findBySalonIdAndActiveTrueOrderByNameAsc(Long salonId);

    Optional<Treatment> findByIdAndSalonIdAndActiveTrue(Long id, Long salonId);

    /** Reservations get their own entity in Stage 5; the table already exists. */
    @Query(value = "select count(*) from reservations where service_id = :id", nativeQuery = true)
    long countReservations(@Param("id") Long id);

    List<Treatment> findBySalonIdInAndActiveTrueOrderByNameAsc(Collection<Long> salonIds);
}