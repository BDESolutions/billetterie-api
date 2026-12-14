package fr.ynov.billetterie.web.dto;

public record ReponseJeton(String jeton, String typeJeton, long expireDansSecondes,
                           ReponseUtilisateur utilisateur) {

    public static ReponseJeton de(String jeton, long expireDansSecondes, ReponseUtilisateur utilisateur) {
        return new ReponseJeton(jeton, "Bearer", expireDansSecondes, utilisateur);
    }
}
