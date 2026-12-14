package fr.ynov.billetterie.service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.domaine.Billet;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * Envoi du billet par email, avec le QR code en piece jointe ET en image inline.
 *
 * Quand app.courriel.actif vaut false (developpement, demo hors-ligne), le mail
 * est seulement journalise : le reste du parcours d'achat reste testable sans
 * serveur SMTP.
 *
 * Un echec d'envoi ne remet jamais en cause le paiement : le billet reste
 * valide et telechargeable depuis l'espace acheteur.
 */
@Service
@Slf4j
public class ServiceCourriel {

    private static final DateTimeFormatter FORMAT_DATE =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'a' HH'h'mm", Locale.FRENCH)
                    .withZone(ZoneId.of("Europe/Paris"));

    private final ObjectProvider<JavaMailSender> expediteurProvider;
    private final ProprietesApplication proprietes;

    public ServiceCourriel(ObjectProvider<JavaMailSender> expediteurProvider,
                           ProprietesApplication proprietes) {
        this.expediteurProvider = expediteurProvider;
        this.proprietes = proprietes;
    }

    public void envoyerBillet(Billet billet, byte[] qrCodePng) {
        String sujet = "Votre billet pour " + billet.getEvenementNom();

        if (!proprietes.courriel().actif()) {
            log.info("[COURRIEL SIMULE] a={} sujet={} billet={} code={}",
                    billet.getAcheteurEmail(), sujet, billet.getId(), billet.getCodeValidation());
            return;
        }

        JavaMailSender expediteur = expediteurProvider.getIfAvailable();
        if (expediteur == null) {
            log.warn("Aucun JavaMailSender configure : envoi du billet {} ignore", billet.getId());
            return;
        }

        try {
            MimeMessage message = expediteur.createMimeMessage();
            MimeMessageHelper aide = new MimeMessageHelper(message, true, "UTF-8");

            aide.setFrom(proprietes.courriel().expediteur());
            aide.setTo(billet.getAcheteurEmail());
            aide.setSubject(sujet);
            aide.setText(corpsHtml(billet), true);

            // Inline pour l'affichage dans le mail, piece jointe pour l'impression.
            aide.addInline("qrcode", new ByteArrayResource(qrCodePng), "image/png");
            aide.addAttachment("billet-" + billet.getCodeValidation() + ".png",
                    new ByteArrayResource(qrCodePng), "image/png");

            expediteur.send(message);
            log.info("Billet {} envoye a {}", billet.getId(), billet.getAcheteurEmail());

        } catch (MessagingException | RuntimeException ex) {
            log.error("Echec d'envoi du billet {} a {}", billet.getId(), billet.getAcheteurEmail(), ex);
        }
    }

    private String corpsHtml(Billet billet) {
        String montant = String.format(Locale.FRENCH, "%.2f", billet.getPrixCentimes() / 100.0);

        return """
                <!DOCTYPE html>
                <html lang="fr">
                <body style="font-family: Arial, Helvetica, sans-serif; color: #1a1a1a;">
                  <h2>Votre billet est confirme</h2>
                  <p>Bonjour %s,</p>
                  <p>Votre paiement a bien ete enregistre. Voici votre billet :</p>
                  <table cellpadding="6" style="border-collapse: collapse;">
                    <tr><td><strong>Evenement</strong></td><td>%s</td></tr>
                    <tr><td><strong>Date</strong></td><td>%s</td></tr>
                    <tr><td><strong>Montant</strong></td><td>%s EUR</td></tr>
                    <tr><td><strong>Reference</strong></td><td><code>%s</code></td></tr>
                  </table>
                  <p style="margin-top: 24px;">Presentez ce QR code a l'entree :</p>
                  <p><img src="cid:qrcode" alt="QR code du billet" width="260" height="260"></p>
                  <p style="color: #666; font-size: 13px;">
                    Ce billet est nominatif et ne peut etre utilise qu'une seule fois.
                  </p>
                </body>
                </html>
                """.formatted(
                billet.getAcheteurNomComplet(),
                billet.getEvenementNom(),
                billet.getEvenementDateDebut() == null ? "-" : FORMAT_DATE.format(billet.getEvenementDateDebut()),
                montant,
                billet.getCodeValidation());
    }
}
