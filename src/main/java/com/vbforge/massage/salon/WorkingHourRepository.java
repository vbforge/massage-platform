package com.vbforge.massage.salon;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import java.util.List;

public interface WorkingHourRepository extends JpaRepository<WorkingHour, Long> {

    List<WorkingHour> findBySalonIdOrderByDayOfWeek(Long salonId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from WorkingHour w where w.salonId = :salonId")
    void clearForSalon(@Param("salonId") Long salonId);

    Optional<WorkingHour> findBySalonIdAndDayOfWeek(Long salonId, int dayOfWeek);

}