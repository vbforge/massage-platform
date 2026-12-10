package com.vbforge.massage.catalog;

import com.vbforge.massage.catalog.CatalogService.SalonCard;
import com.vbforge.massage.common.NotFoundException;
import com.vbforge.massage.salon.Salon;
import com.vbforge.massage.salon.SalonRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** A client's own subscriptions. Every method is keyed by the logged-in client's id. */
@Service
public class SubscriptionService {

    private final SubscriptionRepository subscriptions;
    private final SalonRepository salons;
    private final CatalogService catalog;

    public SubscriptionService(SubscriptionRepository subscriptions, SalonRepository salons, CatalogService catalog) {
        this.subscriptions = subscriptions;
        this.salons = salons;
        this.catalog = catalog;
    }

    @Transactional
    public void subscribe(Long clientId, Long salonId) {
        if (!salons.existsById(salonId)) {
            throw new NotFoundException();
        }
        if (!subscriptions.existsByClientIdAndSalonId(clientId, salonId)) {
            subscriptions.save(new Subscription(clientId, salonId));
        }
    }

    @Transactional
    public void unsubscribe(Long clientId, Long salonId) {
        subscriptions.deleteByClientIdAndSalonId(clientId, salonId);
    }

    @Transactional(readOnly = true)
    public boolean isSubscribed(Long clientId, Long salonId) {
        return subscriptions.existsByClientIdAndSalonId(clientId, salonId);
    }

    @Transactional(readOnly = true)
    public long count(Long salonId) {
        return subscriptions.countBySalonId(salonId);
    }

    @Transactional(readOnly = true)
    public List<SalonCard> mySalons(Long clientId) {
        List<Long> ids = subscriptions.findByClientIdOrderByCreatedAtDesc(clientId).stream()
                .map(Subscription::getSalonId).toList();
        Map<Long, Salon> byId = salons.findAllById(ids).stream()
                .collect(Collectors.toMap(Salon::getId, Function.identity()));
        // keep the newest-subscription-first order
        return catalog.cards(ids.stream().map(byId::get).filter(s -> s != null).toList());
    }
}