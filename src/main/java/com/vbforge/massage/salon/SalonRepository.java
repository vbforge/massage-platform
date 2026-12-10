package com.vbforge.massage.salon;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SalonRepository extends JpaRepository<Salon, Long> {

    Optional<Salon> findByOwnerId(Long ownerId);

    /** Row lock used to serialize bookings per salon. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Salon s where s.id = :id")
    Optional<Salon> lockById(@Param("id") Long id);

    /** Catalog search: salon name, city, or the name/description of an active service. Only salons with services. */
    @Query("""
            select s from Salon s
            where exists (select 1 from Treatment a where a.salonId = s.id and a.active = true)
              and ( lower(s.name) like lower(concat('%', :q, '%'))
                 or lower(s.city) like lower(concat('%', :q, '%'))
                 or exists (select 1 from Treatment t
                            where t.salonId = s.id and t.active = true
                              and ( lower(t.name) like lower(concat('%', :q, '%'))
                                 or lower(coalesce(t.description, '')) like lower(concat('%', :q, '%')) ) ) )
            order by s.name
            """)
    List<Salon> search(@Param("q") String q, Pageable pageable);
}