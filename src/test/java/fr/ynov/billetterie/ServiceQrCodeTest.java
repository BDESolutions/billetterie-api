package fr.ynov.billetterie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import fr.ynov.billetterie.service.ServiceQrCode;

/**
 * Verifie qu'un code de billet fabrique de toutes pieces est rejete
 * sans le moindre acces a la base.
 */
@DisplayName("QR code : signature et generation")
class ServiceQrCodeTest {

    private static final String SECRET = "secret-de-test-pour-la-signature-des-qr";

    private final ServiceQrCode serviceQrCode = new ServiceQrCode(proprietes(SECRET));

    private static ProprietesApplication proprietes(String secret) {
        return new ProprietesApplication(
                new ProprietesApplication.Jwt("secret-jwt-de-test-au-moins-32-cara", Duration.ofHours(1)),
                new ProprietesApplication.Billetterie(secret, Duration.ofMinutes(15),
                        Duration.ofMinutes(1), "http://localhost:3000"),
                new ProprietesApplication.Stripe(false, "", "", "eur"),
                new ProprietesApplication.Courriel(false, "test@test.fr"),
                new ProprietesApplication.Amorce(false),
                List.of("http://localhost:3000"));
    }

    private static Billet billet(String code) {
        return Billet.builder().id("billet-1").codeValidation(code).build();
    }

    @Test
    @DisplayName("Un contenu signe par le service est accepte et rend le code d'origine")
    void allerRetourSignature() {
        String code = "0f1b7a4e-6c2d-4f3a-9b11-2a7c8d4e5f60";

        String contenu = serviceQrCode.contenuPour(billet(code));

        assertThat(contenu).startsWith(code + ".");
        assertThat(serviceQrCode.extraireCodeVerifie(contenu)).isEqualTo(code);
    }

    @Test
    @DisplayName("Un code sans signature est rejete")
    void rejetteCodeSansSignature() {
        assertThatThrownBy(() -> serviceQrCode.extraireCodeVerifie("code-invente"))
                .isInstanceOf(ExceptionMetier.class);
    }

    @Test
    @DisplayName("Une signature falsifiee est rejetee")
    void rejetteSignatureFalsifiee() {
        String contenu = serviceQrCode.contenuPour(billet("code-legitime"));
        String falsifie = contenu.substring(0, contenu.lastIndexOf('.') + 1) + "signatureBidon";

        assertThatThrownBy(() -> serviceQrCode.extraireCodeVerifie(falsifie))
                .isInstanceOf(ExceptionMetier.class);
    }

    @Test
    @DisplayName("Un code signe avec un autre secret est rejete")
    void rejetteSignatureDUnAutreSecret() {
        ServiceQrCode autreInstance = new ServiceQrCode(proprietes("un-tout-autre-secret-de-signature-qr"));
        String contenuEtranger = autreInstance.contenuPour(billet("code-legitime"));

        assertThatThrownBy(() -> serviceQrCode.extraireCodeVerifie(contenuEtranger))
                .isInstanceOf(ExceptionMetier.class);
    }

    @Test
    @DisplayName("Le PNG genere est une image valide et non vide")
    void genereUnPngValide() {
        byte[] png = serviceQrCode.genererPng(serviceQrCode.contenuPour(billet("code-png")));

        assertThat(png).isNotEmpty();
        // Signature d'en-tete PNG : 0x89 'P' 'N' 'G'
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(new String(png, 1, 3, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("PNG");
    }
}
