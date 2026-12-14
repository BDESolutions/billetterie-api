package fr.ynov.billetterie.domaine;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Document(collection = "utilisateurs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Utilisateur {

    @Id
    private String id;

    /** Identifiant de connexion. Index unique : garantit l'unicite cote base, pas seulement cote service. */
    @Indexed(unique = true)
    private String email;

    /** Empreinte BCrypt : le mot de passe en clair n'est jamais stocke. */
    @Field("motDePasseHache")
    private String motDePasseHache;

    private String nomComplet;

    private Role role;

    @Builder.Default
    private boolean actif = true;

    @CreatedDate
    private Instant creeLe;
}
