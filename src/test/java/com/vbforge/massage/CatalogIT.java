package com.vbforge.massage;

import com.vbforge.massage.auth.AuthDtos.RegisterRequest;
import com.vbforge.massage.auth.AuthService;
import com.vbforge.massage.catalog.CatalogService;
import com.vbforge.massage.catalog.CatalogService.SalonCard;
import com.vbforge.massage.catalog.SubscriptionService;
import com.vbforge.massage.salon.Salon;
import com.vbforge.massage.salon.SalonService;
import com.vbforge.massage.salon.TreatmentForm;
import com.vbforge.massage.salon.TreatmentService;
import com.vbforge.massage.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class CatalogIT {

    @Value("${local.server.port}")
    int port;

    @Autowired AuthService auth;
    @Autowired SalonService salons;
    @Autowired TreatmentService treatments;
    @Autowired CatalogService catalog;
    @Autowired SubscriptionService subscriptions;

    RestClient http;
    String tag;

    @BeforeEach
    void setUp() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(status -> true, (req, res) -> { })
                .build();
        tag = UUID.randomUUID().toString().replace("-", "").substring(0, 8);   // unique per test
    }

    @Test
    void searchFindsSalonByNameCityAndServiceType() {
        Salon thai = salonWithService("Studio " + tag, "Thai " + tag);
        Salon relax = salonWithService("Other " + tag, "Relax " + tag);

        assertThat(ids(catalog.search("studio " + tag))).containsExactly(thai.getId());      // by name
        assertThat(ids(catalog.search("thai " + tag))).containsExactly(thai.getId());        // by service type
        assertThat(ids(catalog.search("relax " + tag))).containsExactly(relax.getId());
        assertThat(ids(catalog.search(tag))).containsExactlyInAnyOrder(thai.getId(), relax.getId());
    }

    @Test
    void salonWithoutServicesIsHiddenFromCatalog() {
        Salon empty = newOwnerSalon("Empty " + tag);

        assertThat(catalog.search("empty " + tag)).isEmpty();
    }

    @Test
    void subscriptionsAreIdempotentAndPrivatePerClient() {
        Salon salon = salonWithService("Sub " + tag, "Massage " + tag);
        Long client1 = newClient();
        Long client2 = newClient();

        subscriptions.subscribe(client1, salon.getId());
        subscriptions.subscribe(client1, salon.getId());   // second click changes nothing

        assertThat(subscriptions.count(salon.getId())).isEqualTo(1);
        assertThat(ids(subscriptions.mySalons(client1))).containsExactly(salon.getId());
        assertThat(subscriptions.mySalons(client2)).isEmpty();
        assertThat(subscriptions.isSubscribed(client2, salon.getId())).isFalse();

        subscriptions.unsubscribe(client1, salon.getId());

        assertThat(subscriptions.mySalons(client1)).isEmpty();
        assertThat(subscriptions.count(salon.getId())).isZero();
    }

    @Test
    void publicPagesAreOpenToAnonymousVisitors() {
        Salon salon = salonWithService("Page " + tag, "Deep " + tag);

        ResponseEntity<String> list = http.get().uri("/?q={q}", tag).retrieve().toEntity(String.class);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody()).contains("Page " + tag);

        ResponseEntity<String> page = http.get().uri("/salons/{id}", salon.getId()).retrieve().toEntity(String.class);
        assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page.getBody()).contains("Deep " + tag);

        ResponseEntity<String> missing = http.get().uri("/salons/{id}", 999_999_999L).retrieve().toEntity(String.class);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---- helpers ----

    private Salon salonWithService(String salonName, String serviceName) {
        Salon salon = newOwnerSalon(salonName);
        treatments.create(salon.getId(), new TreatmentForm(serviceName, "desc", 60, new BigDecimal("900.00")));
        return salon;
    }

    private Salon newOwnerSalon(String name) {
        var owner = auth.register(new RegisterRequest("Owner", email(), null, "password123",
                Role.OWNER, name, "Kyiv"));
        return salons.requireSalon(owner.getId());
    }

    private Long newClient() {
        return auth.register(new RegisterRequest("Client", email(), null, "password123",
                Role.CLIENT, null, null)).getId();
    }

    private static List<Long> ids(List<SalonCard> cards) {
        return cards.stream().map(SalonCard::id).toList();
    }

    private static String email() {
        return "u-" + UUID.randomUUID() + "@test.com";
    }
}