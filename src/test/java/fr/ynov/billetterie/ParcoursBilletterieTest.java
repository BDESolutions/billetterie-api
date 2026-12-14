package fr.ynov.billetterie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import fr.ynov.billetterie.depot.BilletDepot;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.domaine.StatutBillet;
import fr.ynov.billetterie.service.ServiceQrCode;

/**
 * Parcours complet de bout en bout :
 * inscription -> creation d'evenement -> ouverture de la vente -> reservation
 * -> paiement -> scan a l'entree -> tentative de second scan.
 *
 * Stripe est desactive (paiement simule) pour que le test n'ait aucune
 * dependance reseau.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = {
        "app.stripe.actif=false",
        "app.courriel.actif=false",
        "app.amorce.actif=false",
        "app.jwt.secret=secret-de-test-jwt-de-plus-de-32-caracteres",
        "app.billetterie.secret-signature=secret-de-test-pour-signer-les-qrcodes"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Parcours complet : achat, paiement, scan")
class ParcoursBilletterieTest {

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private BilletDepot billetDepot;

    @Autowired
    private ServiceQrCode serviceQrCode;

    @Test
    @DisplayName("Le billet paye est accepte une fois, puis refuse au second passage")
    void parcoursComplet() throws Exception {
        String suffixe = String.valueOf(System.nanoTime());

        // --- 1. Comptes ---
        String jetonOrganisateur = inscrire("orga-" + suffixe + "@test.fr", "ORGANISATEUR", "BDE Test");
        String jetonAcheteur = inscrire("client-" + suffixe + "@test.fr", "ACHETEUR", "Camille Test");

        // --- 2. Creation de l'evenement, invisible tant qu'il est en brouillon ---
        String corpsEvenement = json.writeValueAsString(Map.of(
                "nom", "Soiree de test",
                "description", "Evenement cree par le test d'integration",
                "dateDebut", Instant.now().plus(14, ChronoUnit.DAYS).toString(),
                "lieu", "Salle de test",
                "prixCentimes", 1500,
                "placesTotal", 5));

        MvcResult creation = mockMvc.perform(post("/api/evenements")
                        .header("Authorization", "Bearer " + jetonOrganisateur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpsEvenement))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andExpect(jsonPath("$.placesRestantes").value(5))
                .andReturn();

        String evenementId = lire(creation, "id");

        // Un brouillon n'est pas visible publiquement.
        mockMvc.perform(get("/api/evenements/" + evenementId))
                .andExpect(status().isNotFound());

        // --- 3. Ouverture de la vente ---
        mockMvc.perform(put("/api/evenements/" + evenementId + "/statut")
                        .param("statut", "OUVERT")
                        .header("Authorization", "Bearer " + jetonOrganisateur))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("OUVERT"));

        mockMvc.perform(get("/api/evenements/" + evenementId))
                .andExpect(status().isOk());

        // --- 4. Reservation : la place est retiree du stock immediatement ---
        MvcResult reservation = mockMvc.perform(post("/api/billets/reservations")
                        .header("Authorization", "Bearer " + jetonAcheteur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("evenementId", evenementId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("RESERVE"))
                .andExpect(jsonPath("$.paiement.simule").value(true))
                .andReturn();

        String billetId = lire(reservation, "billetId");

        // --- 5. Paiement (simule, Stripe desactive) ---
        mockMvc.perform(post("/api/billets/" + billetId + "/paiement-simule")
                        .header("Authorization", "Bearer " + jetonAcheteur))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("PAYE"))
                .andExpect(jsonPath("$.codeValidation").exists());

        // Le QR code est telechargeable une fois le billet paye.
        mockMvc.perform(get("/api/billets/" + billetId + "/qrcode")
                        .header("Authorization", "Bearer " + jetonAcheteur))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentType(MediaType.IMAGE_PNG));

        // --- 6. Contenu reellement encode dans le QR (code + signature HMAC) ---
        Billet billet = billetDepot.findById(billetId).orElseThrow();
        String contenuQrCode = serviceQrCode.contenuPour(billet);

        // --- 7. Un acheteur n'a pas le droit de scanner ---
        mockMvc.perform(post("/api/scan")
                        .header("Authorization", "Bearer " + jetonAcheteur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", contenuQrCode))))
                .andExpect(status().isForbidden());

        // --- 8. Premier scan : accepte ---
        mockMvc.perform(post("/api/scan")
                        .header("Authorization", "Bearer " + jetonOrganisateur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", contenuQrCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valide").value(true))
                .andExpect(jsonPath("$.scanneLe").exists());

        // --- 9. Second scan du meme billet : refuse ---
        mockMvc.perform(post("/api/scan")
                        .header("Authorization", "Bearer " + jetonOrganisateur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", contenuQrCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valide").value(false))
                .andExpect(jsonPath("$.motif").value("BILLET_DEJA_SCANNE"));

        assertThat(billetDepot.findById(billetId).orElseThrow().getStatut())
                .isEqualTo(StatutBillet.UTILISE);

        // --- 10. Un QR invente est rejete sans toucher au stock ---
        mockMvc.perform(post("/api/scan")
                        .header("Authorization", "Bearer " + jetonOrganisateur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", "code-invente.signatureBidon"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valide").value(false))
                .andExpect(jsonPath("$.motif").value("CODE_VALIDATION_INVALIDE"));

        // --- 11. Statistiques de l'organisateur ---
        mockMvc.perform(get("/api/organisateur/evenements/" + evenementId + "/statistiques")
                        .header("Authorization", "Bearer " + jetonOrganisateur))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesVendues").value(1))
                .andExpect(jsonPath("$.billetsScannes").value(1))
                .andExpect(jsonPath("$.revenusCentimes").value(1500))
                .andExpect(jsonPath("$.tauxRemplissage").value(20.0))
                .andExpect(jsonPath("$.tauxPresence").value(100.0));

        // --- 12. Journal d'audit alimente ---
        mockMvc.perform(get("/api/organisateur/evenements/" + evenementId + "/journal")
                        .header("Authorization", "Bearer " + jetonOrganisateur))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].typeAction").exists());
    }

    @Test
    @DisplayName("Les routes protegees refusent une requete sans jeton")
    void routesProtegees() throws Exception {
        mockMvc.perform(get("/api/billets")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/organisateur/evenements")).andExpect(status().isUnauthorized());
        // /api/auth/moi ne doit pas etre capte par les routes publiques d'authentification
        mockMvc.perform(get("/api/auth/moi")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/scan")).andExpect(status().isUnauthorized());

        // Seul le catalogue public reste accessible sans jeton
        mockMvc.perform(get("/api/evenements")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Une donnee invalide renvoie 400 avec le detail des champs")
    void validationDesDonnees() throws Exception {
        String jeton = inscrire("orga-validation-" + System.nanoTime() + "@test.fr",
                "ORGANISATEUR", "BDE Validation");

        String corpsInvalide = json.writeValueAsString(Map.of(
                "nom", "",
                "dateDebut", Instant.now().minus(2, ChronoUnit.DAYS).toString(),
                "lieu", "",
                "prixCentimes", -100,
                "placesTotal", 0));

        mockMvc.perform(post("/api/evenements")
                        .header("Authorization", "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpsInvalide))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DONNEES_INVALIDES"))
                .andExpect(jsonPath("$.champs.nom").exists())
                .andExpect(jsonPath("$.champs.dateDebut").exists());
    }

    // ------------------------------------------------------------------

    private String inscrire(String email, String role, String nom) throws Exception {
        MvcResult resultat = mockMvc.perform(post("/api/auth/inscription")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", email,
                                "motDePasse", "MotDePasse2026!",
                                "nomComplet", nom,
                                "role", role))))
                .andExpect(status().isCreated())
                .andReturn();

        return lire(resultat, "jeton");
    }

    private String lire(MvcResult resultat, String champ) throws Exception {
        JsonNode noeud = json.readTree(resultat.getResponse().getContentAsString());
        return noeud.get(champ).asText();
    }
}
