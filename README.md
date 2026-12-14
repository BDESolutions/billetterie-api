# API Billetterie evenementielle

Back-end de la plateforme de billetterie pour associations etudiantes.
API REST Spring Boot + MongoDB, conforme a l'architecture imposee par le sujet.

> Perimetre de ce depot : **uniquement le back-end**.
> Le front Next.js, le reverse proxy et le deploiement VPS sont hors perimetre.

---

## 1. Stack

| Brique | Choix | Version |
|---|---|---|
| Langage | Java | 21 |
| Framework | Spring Boot (Web, Security, Data MongoDB, Validation, Mail, Actuator) | 3.4.1 |
| Base de donnees | MongoDB | 7.x |
| Authentification | JWT HS256 (jjwt) | 0.12.6 |
| QR codes | ZXing | 3.5.3 |
| Paiement | Stripe (mode test) | 28.x |
| Documentation | springdoc-openapi / Swagger UI | 2.7.0 |
| Tests | JUnit 5, MockMvc, Testcontainers | - |

## 2. Demarrage rapide

```bash
# 1. MongoDB en local
docker run -d --name mongo-billetterie -p 27017:27017 mongo:7.0

# 2. Variables d'environnement
cp .env.example .env     # puis renseigner JWT_SECRET et BILLET_SECRET

# 3. Lancement
mvn spring-boot:run
```

- API : <http://localhost:8080>
- Documentation interactive : <http://localhost:8080/swagger-ui.html>
- Etat de sante : <http://localhost:8080/actuator/health>

### Comptes de demonstration

Crees automatiquement au premier demarrage si la base est vide
(`app.amorce.actif=true`, desactive en profil `prod`) :

| Role | Email | Mot de passe |
|---|---|---|
| Organisateur | `bde@asso-campus.fr` | `MotDePasse2026!` |
| Acheteur | `etudiant@asso-campus.fr` | `MotDePasse2026!` |

Quatre evenements sont crees, dont un volontairement a 3 places restantes
pour demontrer le comportement du stock sous achats simultanes.

Le fichier `requests.http` deroule tout le parcours, requete par requete.

---

## 3. Le point technique central : aucune survente

C'est l'exigence la plus importante du sujet. Le stock n'est **jamais** modifie
par un cycle « lire en memoire, decrementer en Java, sauvegarder » : entre la
lecture et l'ecriture, deux requetes concurrentes liraient la meme valeur et
vendraient deux fois la meme place (*lost update*).

A la place, `ServiceStock.reserverUnePlace` envoie une seule operation a MongoDB :

```java
Query requete = new Query(Criteria.where("_id").is(evenementId)
        .and("statut").is(StatutEvenement.OUVERT)
        .and("dateDebut").gt(Instant.now())
        .and("placesRestantes").gte(1));   // <-- la condition

Update mutation = new Update().inc("placesRestantes", -1);   // <-- la mutation

mongoTemplate.findAndModify(requete, mutation,
        FindAndModifyOptions.options().returnNew(true), Evenement.class);
```

MongoDB garantit l'atomicite des operations portant sur un **document unique** :
la condition et la mutation sont evaluees sous le meme verrou de document.
Sur N requetes simultanees pour la derniere place, exactement une recoit le
document mis a jour, les autres recoivent `null`.

**Aucune transaction multi-documents n'est necessaire pour ce cas**, donc aucune
contrainte de replica set pour cette garantie precise. Le document evenement est
la seule source de verite du stock ; le billet est cree ensuite, et si cette
creation echoue la place est immediatement rendue.

Le meme motif protege les deux autres sections critiques :

| Transition | Condition atomique | Garantie obtenue |
|---|---|---|
| Stock : `placesRestantes - 1` | `placesRestantes >= 1` | jamais de survente |
| Billet : `RESERVE -> PAYE` | `statut == RESERVE` | webhook Stripe rejouable sans double effet |
| Billet : `PAYE -> UTILISE` | `statut == PAYE` | deux scans simultanes : un seul passe |
| Billet : `RESERVE -> EXPIRE` | `statut == RESERVE` | une place n'est jamais rendue deux fois |

### Verification automatisee

`ServiceStockConcurrenceTest` lance **80 reservations simultanees sur 10 places**
(tous les threads partis au meme instant via un `CountDownLatch`) et verifie que
10 exactement reussissent et que `placesRestantes` vaut 0, jamais une valeur negative.

```bash
mvn test -Dtest=ServiceStockConcurrenceTest
```

---

## 4. Cycle de vie d'un billet

```
                 reservation            paiement confirme          scan a l'entree
   [ stock ] ---------------> RESERVE ------------------> PAYE ---------------> UTILISE
                                 |                          |
                                 | delai depasse            | remboursement
                                 | ou annulation            v
                                 v                      REMBOURSE
                              EXPIRE                        |
                                 |                          |
                                 +-----> place rendue <-----+
```

Une reservation non payee bloque une place pendant `DELAI_PAIEMENT` (15 min par
defaut). Un job planifie (`expirerReservationsEchues`, toutes les minutes) rend
ces places au stock : sans lui, un acheteur qui abandonne son paiement ferait
afficher « complet » a tort.

---

## 5. Endpoints

### Authentification — `/api/auth`

| Methode | Route | Acces | Description |
|---|---|---|---|
| POST | `/inscription` | public | Cree un compte, renvoie un JWT |
| POST | `/connexion` | public | Authentifie, renvoie un JWT |
| GET | `/moi` | authentifie | Profil courant |

### Evenements — `/api/evenements`

| Methode | Route | Acces | Description |
|---|---|---|---|
| GET | `/` | **public** | Catalogue pagine des evenements ouverts a la vente |
| GET | `/{id}` | **public** | Detail (404 si brouillon ou annule) |
| POST | `/` | organisateur | Creation (statut initial `BROUILLON`) |
| PUT | `/{id}` | organisateur | Modification |
| PUT | `/{id}/statut?statut=` | organisateur | `OUVERT` / `CLOTURE` / `ANNULE` |
| DELETE | `/{id}` | organisateur | Suppression, refusee si des billets existent |

### Billets — `/api/billets`

| Methode | Route | Acces | Description |
|---|---|---|---|
| POST | `/reservations` | authentifie | Reserve une place et prepare le paiement |
| GET | `/` | authentifie | Mes billets |
| GET | `/{id}` | proprietaire | Detail du billet |
| GET | `/{id}/qrcode` | proprietaire | QR code en PNG (telechargement direct) |
| POST | `/{id}/annulation` | proprietaire | Annule une reservation non payee |
| POST | `/{id}/paiement-simule` | proprietaire | **Mode demo uniquement** : confirme sans Stripe |

### Paiement — `/api/paiements`

| Methode | Route | Acces | Description |
|---|---|---|---|
| POST | `/webhook` | signature Stripe | Confirmation ou echec de paiement |

### Scan — `/api/scan`

| Methode | Route | Acces | Description |
|---|---|---|---|
| POST | `/` | organisateur | Valide un billet et le marque comme utilise |

### Organisateur — `/api/organisateur`

| Methode | Route | Acces | Description |
|---|---|---|---|
| GET | `/evenements` | organisateur | Mes evenements, tous statuts |
| GET | `/evenements/{id}/inscrits` | organisateur | Liste des inscrits |
| GET | `/evenements/{id}/statistiques` | organisateur | Remplissage, revenus, presence |
| GET | `/evenements/{id}/journal` | organisateur | Journal d'audit |

---

## 6. Securite du billet et du scan

Le QR code ne contient pas seulement l'identifiant du billet, mais
`<codeValidation>.<signature HMAC-SHA256>`.

- `codeValidation` est un UUID v4 : non devinable, unique en base.
- La signature est verifiee **avant tout acces a la base**, avec une comparaison
  a temps constant (`MessageDigest.isEqual`).

Interet concret : a la porte, un code fabrique de toutes pieces est rejete sans
requete MongoDB. Cela protege a la fois contre les tentatives de fraude et
contre la charge inutile pendant le rush de l'entree.

Le secret de signature (`BILLET_SECRET`) est **distinct** du secret JWT : la
fuite de l'un ne compromet pas l'autre.

Autres mesures :

- mots de passe haches en **BCrypt cout 12**, jamais stockes en clair ;
- connexion : meme reponse que l'email soit inconnu ou le mot de passe faux,
  pour ne pas reveler quels comptes existent ;
- API **stateless** (aucune session), CSRF desactive car aucun cookie d'auth ;
- CORS restreint aux origines declarees dans `ORIGINES_AUTORISEES` ;
- le scan verifie que l'organisateur est bien **proprietaire de l'evenement**,
  et cette verification a lieu *avant* toute mutation, pour ne jamais consommer
  un billet par erreur ;
- Swagger desactive en profil `prod`, traces d'erreur jamais renvoyees au client.

---

## 7. Paiement Stripe

### Mode demo (par defaut, `STRIPE_ACTIF=false`)

Aucun appel reseau. La reservation renvoie une reference simulee, et
`POST /api/billets/{id}/paiement-simule` confirme le billet.
Le parcours complet est demontrable sans connexion Internet.

### Mode test reel (`STRIPE_ACTIF=true`)

1. Renseigner `STRIPE_CLE_PRIVEE` (`sk_test_...`).
2. Exposer le webhook en local :

```bash
stripe listen --forward-to localhost:8080/api/paiements/webhook
# reporter le secret affiche (whsec_...) dans STRIPE_SECRET_WEBHOOK
```

3. Carte de test : `4242 4242 4242 4242`, date future, CVC quelconque.

La cle secrete **ne quitte jamais le serveur** : le front ne recoit que le
`client_secret` du PaymentIntent, qui ne permet de regler que ce montant precis.
Le webhook est authentifie par la seule verification de sa signature HMAC —
sans elle, n'importe qui pourrait declarer un billet comme paye.

---

## 8. Envoi du billet

Le sujet laisse le choix « email ou telechargement direct » : les deux sont implementes.

- **Email** : message HTML avec le QR en image inline *et* en piece jointe.
  Avec `COURRIEL_ACTIF=false`, le mail est seulement journalise.
  Pour tester reellement en local : `docker run -d -p 1025:1025 -p 8025:8025 mailhog/mailhog`
  puis `COURRIEL_ACTIF=true` (interface sur <http://localhost:8025>).
- **Telechargement** : `GET /api/billets/{id}/qrcode` renvoie le PNG.

Un echec d'envoi d'email ne remet jamais en cause le paiement : le billet reste
valide et telechargeable.

---

## 9. Erreurs et validation

Toutes les erreurs suivent le format **RFC 7807 ProblemDetail**, avec un champ
`code` stable exploitable par le front :

```json
{
  "type": "https://billetterie.ynov.fr/erreurs/places_epuisees",
  "title": "Conflict",
  "status": 409,
  "detail": "Il n'y a plus de places disponibles pour cet evenement",
  "code": "PLACES_EPUISEES",
  "horodatage": "2026-12-14T13:42:10.512Z",
  "placesRestantes": 0
}
```

Les erreurs de validation listent les champs fautifs :

```json
{
  "status": 400,
  "code": "DONNEES_INVALIDES",
  "champs": {
    "nom": "Le nom est obligatoire",
    "dateDebut": "La date de debut doit etre dans le futur"
  }
}
```

Le catalogue complet est dans `erreur/CodeErreur.java` : places epuisees,
evenement passe, billet deja scanne, reservation expiree, capacite inferieure
aux ventes, etc.

## 10. Journal d'audit

Chaque action sensible est tracee dans la collection `journal_actions`
**et** dans les logs applicatifs (redondance volontaire : les logs survivent a
une indisponibilite de la base).

Actions tracees : `INSCRIPTION`, `CONNEXION`, `RESERVATION`, `PAIEMENT`,
`ANNULATION`, `EXPIRATION_RESERVATION`, `SCAN`.

Chaque entree porte le resultat (`SUCCES` / `ECHEC`) : les tentatives **rejetees**
sont auditees aussi, ce qui permet de reconstituer un incident a la porte
(« ce billet a ete presente 3 fois, refuse 2 fois »).

Aucun service ne modifie ni ne supprime une entree existante.

## 11. Tests

```bash
mvn test                                        # tout
mvn test -Dtest=ServiceStockConcurrenceTest     # non-survente sous concurrence
mvn test -Dtest=ParcoursBilletterieTest         # parcours complet achat -> scan
mvn test -Dtest=ServiceQrCodeTest               # signature des QR codes
```

| Classe | Ce qu'elle verifie |
|---|---|
| `ServiceStockConcurrenceTest` | 80 reservations simultanees sur 10 places : 10 reussites exactement, stock jamais negatif, capacite non reductible sous les ventes |
| `ParcoursBilletterieTest` | Parcours de bout en bout : inscription, creation, ouverture, reservation, paiement, QR, scan accepte, second scan refuse, QR invente refuse, statistiques, audit, droits |
| `ServiceQrCodeTest` | Signature valide acceptee, signature falsifiee ou signee avec un autre secret rejetee, PNG valide |

Les tests a base de base de donnees utilisent **Testcontainers** : Docker doit
tourner, la premiere execution telecharge l'image `mongo:7.0`.

## 12. Variables d'environnement

Voir `.env.example`. Les trois indispensables en production :

| Variable | Role |
|---|---|
| `MONGODB_URI` | Connexion MongoDB |
| `JWT_SECRET` | Signature des jetons — **32 caracteres minimum** |
| `BILLET_SECRET` | Signature des QR codes, distinct du precedent |

Generer un secret : `openssl rand -base64 48`

En production, lancer avec `--spring.profiles.active=prod` : amorce desactivee,
Swagger coupe, logs reduits.

## 13. Structure du projet

```
src/main/java/fr/ynov/billetterie/
├── domaine/      Documents MongoDB et enums (Utilisateur, Evenement, Billet, JournalAction)
├── depot/        Interfaces Spring Data
├── service/      Logique metier
│   └── ServiceStock.java        <-- decrement atomique du stock
├── securite/     JWT, filtre d'authentification, UserDetails
├── config/       Securite, Mongo, OpenAPI, proprietes typees
├── web/          Controleurs REST
│   └── dto/      Records d'entree et de sortie
├── erreur/       Catalogue d'erreurs et gestionnaire global
└── amorce/       Jeu de donnees de demonstration
```

Les noms sont en francais pour rester coherents avec le vocabulaire du sujet et
celui de l'asso (« organisateur », « acheteur », « billet », « scan »).
