package com.vbforge.massage.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    boolean existsByClientIdAndSalonId(Long clientId, Long salonId);

    long deleteByClientIdAndSalonId(Long clientId, Long salonId);

    List<Subscription> findByClientIdOrderByCreatedAtDesc(Long clientId);

    long countBySalonId(Long salonId);
}