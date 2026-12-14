package fr.ynov.billetterie.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import fr.ynov.billetterie.config.ProprietesApplication;
import fr.ynov.billetterie.domaine.Billet;
import fr.ynov.billetterie.erreur.CodeErreur;
import fr.ynov.billetterie.erreur.ExceptionMetier;
import lombok.extern.slf4j.Slf4j;

/**
 * Generation et verification du contenu des QR codes.
 *
 * Le QR ne contient pas seulement l'identifiant du billet mais
 * "<codeValidation>.<signature HMAC-SHA256>".
 *
 * Interet : un code fabrique de toutes pieces est rejete par la verification
 * de signature, donc sans le moindre acces a la base. Cela evite qu'un
 * visiteur puisse tenter des codes au hasard a la porte, et limite la charge
 * sur MongoDB pendant le rush de l'entree.
 */
@Service
@Slf4j
public class ServiceQrCode {

    private static final String ALGORITHME = "HmacSHA256";
    private static final char SEPARATEUR = '.';
    private static final int TAILLE_PAR_DEFAUT = 320;

    private final byte[] secret;

    public ServiceQrCode(ProprietesApplication proprietes) {
        this.secret = proprietes.billetterie().secretSignature().getBytes(StandardCharsets.UTF_8);
    }

    /** Contenu textuel a encoder dans le QR code d'un billet. */
    public String contenuPour(Billet billet) {
        String code = billet.getCodeValidation();
        return code + SEPARATEUR + signer(code);
    }

    /**
     * Verifie la signature d'un contenu scanne et renvoie le code de validation.
     *
     * @throws ExceptionMetier si le format ou la signature est invalide.
     */
    public String extraireCodeVerifie(String contenuScanne) {
        String contenu = contenuScanne == null ? "" : contenuScanne.trim();
        int position = contenu.lastIndexOf(SEPARATEUR);

        if (position <= 0 || position == contenu.length() - 1) {
            throw new ExceptionMetier(CodeErreur.CODE_VALIDATION_INVALIDE);
        }

        String code = contenu.substring(0, position);
        String signatureFournie = contenu.substring(position + 1);

        // Comparaison a temps constant : evite de reveler la signature attendue
        // caractere par caractere en mesurant le temps de reponse.
        if (!MessageDigest.isEqual(
                signatureFournie.getBytes(StandardCharsets.UTF_8),
                signer(code).getBytes(StandardCharsets.UTF_8))) {
            throw new ExceptionMetier(CodeErreur.CODE_VALIDATION_INVALIDE);
        }

        return code;
    }

    /** Image PNG du QR code, prete a etre envoyee par email ou telechargee. */
    public byte[] genererPng(String contenu) {
        return genererPng(contenu, TAILLE_PAR_DEFAUT);
    }

    public byte[] genererPng(String contenu, int taille) {
        Map<EncodeHintType, Object> options = new EnumMap<>(EncodeHintType.class);
        // Niveau M : tolere environ 15 % de salissure ou de reflet sur l'ecran du telephone.
        options.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        options.put(EncodeHintType.MARGIN, 1);
        options.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());

        try (ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            BitMatrix matrice = new QRCodeWriter()
                    .encode(contenu, BarcodeFormat.QR_CODE, taille, taille, options);
            MatrixToImageWriter.writeToStream(matrice, "PNG", sortie);
            return sortie.toByteArray();
        } catch (WriterException | IOException ex) {
            log.error("Echec de generation du QR code", ex);
            throw new ExceptionMetier(CodeErreur.ERREUR_INTERNE, "Impossible de generer le QR code");
        }
    }

    private String signer(String valeur) {
        try {
            Mac mac = Mac.getInstance(ALGORITHME);
            mac.init(new SecretKeySpec(secret, ALGORITHME));
            byte[] empreinte = mac.doFinal(valeur.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(empreinte);
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("Configuration HMAC invalide", ex);
        }
    }
}
