package fr.ynov.billetterie;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import fr.ynov.billetterie.domaine.Evenement;
import fr.ynov.billetterie.domaine.StatutEvenement;
import fr.ynov.billetterie.service.ServiceStock;

/**
 * Test central du projet : verifier qu'on ne survend jamais.
 *
 * On lance volontairement beaucoup plus de clients simultanes que de places
 * disponibles. Si le decrement n'etait pas atomique (lecture puis ecriture
 * cote Java), plusieurs threads liraient la meme valeur de placesRestantes
 * et le compteur finirait negatif : le test echouerait.
 */
@DataMongoTest
@Testcontainers
@Import(ServiceStock.class)
@DisplayName("Stock : aucune survente sous requetes concurrentes")
class ServiceStockConcurrenceTest {

    private static final int PLACES_DISPONIBLES = 10;
    private static final int CLIENTS_SIMULTANES = 80;

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

    @Autowired
    private ServiceStock serviceStock;

    @Autowired
    private MongoTemplate mongoTemplate;

    private String evenementId;

    @BeforeEach
    void preparerEvenement() {
        mongoTemplate.dropCollection(Evenement.class);

        Evenement evenement = mongoTemplate.save(Evenement.builder()
                .nom("Soiree test de charge")
                .dateDebut(Instant.now().plus(7, ChronoUnit.DAYS))
                .lieu("Salle de test")
                .prixCentimes(1000)
                .placesTotal(PLACES_DISPONIBLES)
                .placesRestantes(PLACES_DISPONIBLES)
                .statut(StatutEvenement.OUVERT)
                .organisateurId("organisateur-test")
                .version(0L)
                .build());

        this.evenementId = evenement.getId();
    }

    @Test
    @DisplayName("80 reservations simultanees sur 10 places : exactement 10 reussissent")
    void aucuneSurventeSousConcurrence() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(24);
        CountDownLatch signalDepart = new CountDownLatch(1);
        AtomicInteger reussites = new AtomicInteger();
        AtomicInteger refus = new AtomicInteger();

        List<Future<?>> travaux = new ArrayList<>();
        for (int i = 0; i < CLIENTS_SIMULTANES; i++) {
            travaux.add(pool.submit(() -> {
                // Tous les threads partent au meme instant pour maximiser la collision.
                signalDepart.await();
                if (serviceStock.reserverUnePlace(evenementId) != null) {
                    reussites.incrementAndGet();
                } else {
                    refus.incrementAndGet();
                }
                return null;
            }));
        }

        signalDepart.countDown();
        for (Future<?> travail : travaux) {
            travail.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();

        Evenement apres = mongoTemplate.findById(evenementId, Evenement.class);

        assertThat(reussites.get())
                .as("nombre de places effectivement vendues")
                .isEqualTo(PLACES_DISPONIBLES);
        assertThat(refus.get())
                .as("clients refuses faute de place")
                .isEqualTo(CLIENTS_SIMULTANES - PLACES_DISPONIBLES);
        assertThat(apres).isNotNull();
        assertThat(apres.getPlacesRestantes())
                .as("le stock ne doit jamais passer sous zero")
                .isZero();
    }

    @Test
    @DisplayName("Un evenement cloture ne laisse plus reserver")
    void refuseSiEvenementNonOuvert() {
        mongoTemplate.updateFirst(
                new Query(Criteria.where("_id").is(evenementId)),
                new Update().set("statut", StatutEvenement.CLOTURE),
                Evenement.class);

        assertThat(serviceStock.reserverUnePlace(evenementId)).isNull();
    }

    @Test
    @DisplayName("Un evenement deja passe ne laisse plus reserver")
    void refuseSiEvenementPasse() {
        mongoTemplate.updateFirst(
                new Query(Criteria.where("_id").is(evenementId)),
                new Update().set("dateDebut", Instant.now().minus(1, ChronoUnit.DAYS)),
                Evenement.class);

        assertThat(serviceStock.reserverUnePlace(evenementId)).isNull();
    }

    @Test
    @DisplayName("La liberation rend exactement une place")
    void liberationRendUnePlace() {
        assertThat(serviceStock.reserverUnePlace(evenementId)).isNotNull();
        serviceStock.libererUnePlace(evenementId);

        Evenement apres = mongoTemplate.findById(evenementId, Evenement.class);
        assertThat(apres).isNotNull();
        assertThat(apres.getPlacesRestantes()).isEqualTo(PLACES_DISPONIBLES);
    }

    @Test
    @DisplayName("La capacite ne peut pas descendre sous les places deja vendues")
    void capaciteNePeutPasPasserSousLesVentes() {
        for (int i = 0; i < 8; i++) {
            assertThat(serviceStock.reserverUnePlace(evenementId)).isNotNull();
        }
        // 8 vendues, 2 restantes : retirer 5 places est impossible.
        assertThat(serviceStock.ajusterCapacite(evenementId, -5)).isNull();
        // Retirer les 2 places encore libres est possible.
        assertThat(serviceStock.ajusterCapacite(evenementId, -2)).isNotNull();

        Evenement apres = mongoTemplate.findById(evenementId, Evenement.class);
        assertThat(apres).isNotNull();
        assertThat(apres.getPlacesTotal()).isEqualTo(8);
        assertThat(apres.getPlacesRestantes()).isZero();
    }
}
