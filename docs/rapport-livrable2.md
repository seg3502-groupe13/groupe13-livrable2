# Livrable 2 · Domaine

**CAR-HMS — Système de gestion des événements de randonnée du Club de randonnée Cairn**

**Groupe 13**

SEG 3502 — Architecture et conception de logiciels

Professeur Kalonji Kalala

27 novembre 2026

| Membre | GitHub | Numéro d’étudiant |
| --- | --- | --- |
| Raphaelle Ghanem | `raphgh` | 300355381 |
| Xavier Lermusieaux | `Egzavyer` | 300152646 |

## 2. Sommaire exécutif

Ce document présente la conception tactique du CAR-HMS à l’équipe de développement et au correcteur. Il décrit les agrégats, les collaborations qui réalisent les commandes et les contrats Cucumber qui vérifient leur comportement.

## 3. Description de l’équipe et des rôles

| Membre | Répartition proposée pour la revue et la validation |
| --- | --- |
| Raphaelle Ghanem | Randonnées, sentiers, notifications et modèle du rapport. Revue du modèle, des séquences et des contrats de consultation, de fermeture, de création, d’annulation et de rappel de randonnée. |
| Xavier Lermusieaux | Identité, randonneurs et inscriptions. Revue du modèle, des séquences et des contrats d’enregistrement, de modification du profil, de changement d’adhésion, d’approbation et de gestion des inscriptions. |

Cette répartition vise une charge égale et reste à confirmer par les membres. Les heures et la participation individuelle à ce livrable restent à renseigner après la revue de l’équipe.

## 4. Hypothèses et décisions de conception

- **Référence fonctionnelle.** Les règles et contrats du livrable 1 servent de base. La solution de référence du projet n’était pas accessible pendant le travail.
- **Frontières.** Les sept sous-domaines du livrable 1 sont conservés. Les façades appliquent les règles locales et les commandes coordonnent les sous-domaines. Les clés d’agrégats sont des chaînes attribuées par leurs fabriques. Les associations interagrégats utilisent ces clés.
- **Persistance et événements.** Les contrats utilisent les dépôts et fabriques en mémoire. Les changements persistés produisent un événement horodaté après sauvegarde. Une consultation ou une commande qui ne change aucun état n’émet aucun événement.
- **Dates et heures.** Les échéances et historiques comparent des instants. Les dates civiles, dont la date de randonnée, la saison et la certification, sont interprétées dans le fuseau `America/Toronto`. La fenêtre maximale de 14 jours correspond à 14 périodes de 24 heures.
- **Sentiers.** Une copie CCN vérifiée et en lecture seule sert pendant une indisponibilité signalée par le fournisseur. Un résultat absent du fournisseur disponible est traité comme un sentier introuvable. Un intervalle saisonnier inclut ses deux bornes et peut traverser le 31 décembre. La randonnée conserve un instantané du nom, de la difficulté et du départ du sentier à la création.
- **Consultation et cycle de vie.** La recherche accepte un fragment de nom sans distinction de casse et départage les départs simultanés par identifiant. L’état terminé est déduit de l’instant de départ pour une randonnée non annulée. Une demande de fermeture avant l’échéance ou à partir du départ laisse l’historique intact.
- **Inscriptions.** Le nombre de confirmations détermine les places libres. L’organisateur mène sa propre randonnée et n’y réserve aucune place. Le dépôt restitue la liste d’attente dans l’ordre de l’inscription, y compris en cas d’horodatages identiques. L’événement de promotion conserve l’identifiant du compte qui a libéré la place. Une instance partagée de `HikesFacade` sérialise les opérations qui modifient la randonnée et ses inscriptions. La persistance transactionnelle sera traitée avec les adaptateurs du livrable 3.
- **Notifications.** Le courriel est enregistré en attente avant la tentative de livraison. La clé contient le type de message, les identifiants de randonnée et de destinataire et, selon le type, celui de l’inscription. Un échec temporaire laisse le message disponible pour une reprise. La reprise ignore les messages déjà acceptés par le service. Un rappel est dû 24 heures avant le départ. En cas de retard ou de panne de courriel, `sendHikeReminder` vérifie à nouveau l’état de la randonnée et des inscriptions avant tout envoi. Les prévisions sont demandées une fois par invocation pour le lieu et l’instant du départ. Un résultat indisponible donne un rappel sans avertissement.
- **Rapports.** Le domaine Reporting agrège une projection en lecture seule par sentier. La projection fournit la date civile de début, le statut d’annulation et le nombre d’inscriptions confirmées. Les deux bornes de période sont inclusives.

- Le code d’invitation est vérifié auprès du registre fourni par le club. Son émission et sa consommation relèvent de ce registre. L’application calcule l’âge à la date locale de l’enregistrement et horodate la décharge avec la même horloge. Le tuteur est conservé pour les mineurs.
- L’adresse de courriel sert de clé de recherche du compte. L’identité la normalise en supprimant les espaces extérieurs et en ignorant la casse. Le profil utilise le même identifiant que le compte et garde le courriel normalisé pour les notifications. La vérification d’unicité et l’enregistrement sont sérialisés dans l’instance de la commande.
- Le service applicatif de hachage produit un vérificateur salé. Le compte reçoit seulement ce vérificateur. Les deux fabriques préparent le compte et le profil avant leur sauvegarde, puis chaque façade annonce la création de son agrégat. Les dépôts de test sauvegardent directement en mémoire. La coordination transactionnelle des futures écritures persistantes relève du livrable 3.
- La session fournit l’identité du compte et le droit administratif. Le propriétaire peut remplacer ses champs personnels, et l’administrateur peut gérer l’adhésion et la certification. Une certification enregistrée constitue l’approbation d’organisateur. Son autorisation pour une randonnée est évaluée à la date de début et selon la difficulté, avec les bornes de validité incluses. Le niveau maximal est un champ obligatoire et typé du contrat Kotlin. Le scénario d’approbation invalide couvre le numéro absent et l’ordre des dates.
- Une instance partagée de `HikersFacade` sérialise les modifications de profil, d’adhésion et de certification. Une commande qui répète les mêmes valeurs confirme l’état existant sans émettre d’événement de modification.

## 5. Modèle du domaine

Les losanges ouverts indiquent les agrégations internes et les multiplicités figurent aux extrémités. Les dépendances étiquetées par un attribut d’identifiant indiquent des références entre agrégats. Les énumérations sont des types de valeurs. Les façades et ports qui coordonnent les agrégats figurent dans les réalisations.

### Randonnées (`hikes`)

L’agrégat `Hike` possède le plan, les données nécessaires du sentier à la création et l’historique des statuts. Chaque randonnée référence un profil par `organizerId` et un sentier CCN par `trailId`. Un profil ou un sentier peut être référencé par zéro à plusieurs randonnées. Chaque changement possède un `actorId` qui désigne un compte ou le système.

```mermaid
classDiagram
    direction LR
    class Hike {
        <<entité-racine>>
        +String id
        +String organizerId
        +Instant createdAt
        +statusAt(now) HikeStatus
        +isRegistrationOpen(now) Boolean
    }
    class HikePlan {
        <<objet-valeur>>
        +String title
        +String description
        +Instant startAt
        +Long expectedDurationMinutes
        +Instant registrationDeadline
        +Int capacity
    }
    class TrailSnapshot {
        <<objet-valeur>>
        +String trailId
        +String name
        +HikeDifficulty difficulty
        +String meetingPoint
    }
    class HikeStatusChange {
        <<objet-valeur>>
        +HikeStatus status
        +Instant occurredAt
        +String actorId
        +String? reason
    }
    class HikeStatus {
        <<objet-valeur>>
        OPEN
        FULL
        CLOSED
        CANCELLED
        COMPLETED
    }
    class HikeDifficulty {
        <<objet-valeur>>
        EASY
        MODERATE
        HARD
        VERY_HARD
    }
    class HikeCreated {
        <<événement-valeur>>
        +String hikeId
        +String organizerId
        +Instant occurredAt
    }
    class HikeStatusChanged {
        <<événement-valeur>>
        +String hikeId
        +HikeStatus previous
        +HikeStatusChange change
    }
    class Hiker {
        <<entité-racine>>
        +String id
    }
    class Trail {
        <<entité-racine>>
        +String id
    }
    class Account {
        <<entité-racine>>
        +String id
    }
    Hike "1" o-- "1" HikePlan
    Hike "1" o-- "1" TrailSnapshot
    Hike "1" o-- "1..*" HikeStatusChange
    TrailSnapshot "0..*" --> "1" HikeDifficulty
    HikeStatusChange "0..*" --> "1" HikeStatus
    HikeStatusChanged "0..1" --> "1" HikeStatusChange
    Hike "0..*" ..> "1" Hiker : organizerId
    TrailSnapshot "0..*" ..> "1" Trail : trailId
    HikeStatusChange "0..*" ..> "0..1" Account : actorId
```

### Sentiers (`trails`)

`Trail` identifie un enregistrement du catalogue CCN exploité en lecture seule. Une saison contient ses deux dates annuelles inclusives et peut chevaucher le changement d’année. Un ensemble de saisons vide ne permet aucune date.

```mermaid
classDiagram
    direction LR
    class Trail {
        <<entité-racine>>
        +String id
        +String name
        +HikeDifficulty difficulty
        +String meetingPoint
        +Boolean inNationalCapitalRegion
        +Boolean hikingPermitted
    }
    class TrailSeason {
        <<objet-valeur>>
        +MonthDay from
        +MonthDay through
        +includes(date) Boolean
    }
    class TrailSnapshot {
        <<objet-valeur>>
        +String trailId
        +String name
        +HikeDifficulty difficulty
        +String meetingPoint
    }
    Trail "1" o-- "0..*" TrailSeason
    TrailSnapshot "0..*" ..> "1" Trail : trailId
```

### Randonneurs (`hikers`)

`Hiker` est la racine de l’agrégat Profil. L’ID du compte d’identité est repris comme ID de profil. Les autres sous-domaines référencent le profil par cet identifiant. Le niveau d’habileté provient du profil personnel. La certification enregistre le niveau maximal autorisé. Les valeurs d’adresse et de contact d’urgence font partie du profil personnel.

```mermaid
classDiagram
    class Hiker {
        <<entité-racine>>
        +String id
        +String email
        +LocalDate dateOfBirth
        +String name
        +SkillLevel skillLevel
        +MembershipStatus membershipStatus
    }
    class PersonalProfile {
        <<objet-valeur>>
        +String firstName
        +String lastName
        +String phone
        +SkillLevel skillLevel
    }
    class Address {
        <<objet-valeur>>
        +String street
        +String city
        +String province
        +String postalCode
        +String country
    }
    class EmergencyContact {
        <<objet-valeur>>
        +String name
        +String phone
    }
    class SkillLevel {
        <<objet-valeur>>
        BEGINNER
        INTERMEDIATE
        ADVANCED
        EXPERT
    }
    class MembershipStatus {
        <<objet-valeur>>
        ACTIVE
        EXPIRED
        SUSPENDED
    }
    class LiabilityWaiver {
        <<objet-valeur>>
        +Instant acceptedAt
        +String? legalGuardianName
    }
    class OrganizerCertification {
        <<objet-valeur>>
        +String certificateNumber
        +LocalDate issuedOn
        +LocalDate expiresOn
        +HikeDifficulty maximumDifficulty
        +covers(date, difficulty) Boolean
    }
    class Account {
        <<entité-racine>>
        +String id
    }
    Hiker "1" o-- "1" PersonalProfile : profile
    PersonalProfile "1" o-- "1" Address : address
    PersonalProfile "1" o-- "1" EmergencyContact : emergencyContact
    Hiker "1" o-- "1" LiabilityWaiver : waiver
    Hiker "1" o-- "0..1" OrganizerCertification : organizerCertification
    Hiker "0..1" ..> "1" Account : id
```

`HikersFacade` expose les opérations sur l’agrégat et fait appel à `HikerFactory`, `HikerRepository` et au service de validation `InvitationCodes`. Les événements `HikerRegistered`, `HikerProfileUpdated`, `HikerMembershipUpdated` et `OrganizerApproved` référencent le profil par son ID.

### Identité (`identity`)

`Account` est la racine de l’agrégat Compte. La session fournit une valeur d’autorisation avec une référence par `accountId`. Le profil du sous-domaine Randonneurs référence le compte en utilisant le même ID.

```mermaid
classDiagram
    class Account {
        <<entité-racine>>
        +String id
    }
    class EmailAddress {
        <<objet-valeur>>
        +String value
    }
    class PasswordCredential {
        <<objet-valeur>>
        +String encoded
    }
    class SessionAccount {
        <<objet-valeur>>
        +String accountId
        +Boolean isAdministrator
    }
    Account "1" o-- "1" EmailAddress : email
    Account "1" o-- "1" PasswordCredential : credential
    SessionAccount "0..*" ..> "1" Account : accountId
```

`IdentityFacade` prépare et sauvegarde les comptes par `AccountFactory` et `AccountRepository`. L’événement `AccountRegistered` porte l’ID du compte et l’instant de création.

### Inscriptions (`registrations`)

```mermaid
classDiagram
    class Registration {
        <<entité-racine>>
        +String id
        +String hikeId
        +String hikerId
        +RegistrationStatus status
        +Instant registeredAt
        +cancel() Registration
        +promote() Registration
    }
    class RegistrationStatus {
        <<objet-valeur>>
        CONFIRMED
        WAITLISTED
        CANCELLED
    }
    class Hike {
        <<entité-racine>>
        +String id
    }
    class Hiker {
        <<entité-racine>>
        +String id
    }
    class RegistrationCreated {
        <<événement-valeur>>
        +String registrationId
        +String hikeId
        +String hikerId
        +RegistrationStatus status
        +Instant occurredAt
    }
    class RegistrationStatusChanged {
        <<événement-valeur>>
        +String registrationId
        +String hikeId
        +String hikerId
        +RegistrationStatus previousStatus
        +RegistrationStatus status
        +String actorId
        +Instant occurredAt
    }
    Registration "0..*" ..> "1" Hike : hikeId
    Registration "0..*" ..> "1" Hiker : hikerId
```

`Registration` est la racine de l'agrégat Inscriptions. Le dépôt énumère les inscriptions d'une randonnée en ordre de création. Cet ordre départage les inscriptions horodatées au même instant.

### Notifications (`notifications`)

```mermaid
classDiagram
    class Notification {
        <<entité-racine>>
        +String id
        +DeliveryStatus status
    }
    class NotificationKey {
        <<objet-valeur>>
        +NotificationKind kind
        +String hikeId
        +String hikerId
        +String? registrationId
    }
    class MessageContent {
        <<objet-valeur>>
        +String recipientEmail
        +String subject
        +String body
    }
    class DeliveryStatus {
        <<objet-valeur>>
        PENDING
        SENT
    }
    class NotificationKind {
        <<objet-valeur>>
        CONFIRMATION
        WAITLIST
        PROMOTION
        HIKE_CANCELLATION
        REMINDER
    }
    class Precipitation {
        <<objet-valeur>>
        NONE
        RAIN
        SNOW
    }
    class NotificationQueued {
        <<événement-valeur>>
        +String notificationId
        +Instant occurredAt
    }
    class NotificationSent {
        <<événement-valeur>>
        +String notificationId
        +Instant occurredAt
    }
    class Hike {
        <<entité-racine>>
    }
    class Hiker {
        <<entité-racine>>
    }
    class Registration {
        <<entité-racine>>
    }
    Notification "1" o-- "1" NotificationKey
    Notification "1" o-- "1" MessageContent
    Notification "0..*" --> "1" DeliveryStatus
    NotificationKey "0..*" --> "1" NotificationKind
    NotificationKey "0..*" ..> "1" Hike : hikeId
    NotificationKey "0..*" ..> "1" Hiker : hikerId
    NotificationKey "0..*" ..> "0..1" Registration : registrationId
    NotificationQueued "0..1" ..> "1" Notification : notificationId
    NotificationSent "0..1" ..> "1" Notification : notificationId
```

`Precipitation` est une valeur transmise lors de la composition du rappel. L’agrégat conserve le contenu ainsi composé et le statut de sa livraison.

### Rapports (`reporting`)

```mermaid
classDiagram
    class ReportPeriod {
        <<objet-valeur>>
        +LocalDate start
        +LocalDate end
    }
    class TrailHikeUsage {
        <<objet-valeur>>
        +LocalDate startDate
        +Boolean cancelled
        +Int confirmedParticipants
    }
    class TrailUsageReport {
        <<objet-valeur>>
        +Int hikes
        +Int participants
        +Int cancelledHikes
    }
```

Ces trois valeurs sont calculées en lecture seule. `TrailUsageSource.forTrail(trailId)` fournit les observations servant au calcul.

## 6. Réalisations de cas d’utilisation

Le niveau 1 suit les appels entre la commande et les façades. Le niveau 2 détaille les objets, les fabriques, les dépôts et les événements. L’identité de l’acteur provient de la session pour les commandes utilisateur. Une demande invalide est rejetée avant les changements métier.

### UC01 · Parcourir les randonnées (`browseHikes`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor Reader as Visiteur ou randonneur
    participant UC as BrowseHikes
    participant H as HikersFacade
    participant R as HikesFacade
    participant I as RegistrationsFacade
    Reader->>UC: browseHikes(filtres)
    opt Session d’un randonneur
        UC->>H: find(accountId)
        H-->>UC: niveau
    end
    UC->>R: all()
    R-->>UC: randonnées
    UC->>UC: Filtrer et trier
    loop Pour chaque randonnée retenue
        UC->>H: find(organizerId)
        UC->>I: confirmedCount(hikeId)
        UC->>UC: Calculer les places et l’adéquation au niveau
    end
    UC-->>Reader: résultats publics ou liste vide
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant UC as BrowseHikesImplementation
    participant S as CurrentSession
    participant HH as HikersFacade
    participant HP as HikerRepository
    participant HF as HikesFacade
    participant D as HikeRepository
    participant H as Hike
    participant RF as RegistrationsFacade
    participant RP as RegistrationRepository
    UC->>S: account()
    opt Compte lié à un profil
        UC->>HH: find(accountId)
        HH->>HP: find(accountId)
        HH-->>UC: skillLevel
    end
    UC->>HF: all()
    HF->>D: all()
    D-->>HF: randonnées
    HF-->>UC: instantané des randonnées
    loop Pour chaque randonnée
        UC->>H: isRegistrationOpen(now)
        H-->>UC: admissibilité à la consultation
    end
    UC->>UC: Appliquer les filtres et trier par début puis id
    loop Pour chaque résultat
        UC->>HH: find(organizerId)
        HH->>HP: find(organizerId)
        HH-->>UC: nom de l’organisateur
        UC->>RF: confirmedCount(hikeId)
        RF->>RP: findByHike(hikeId)
        RF-->>UC: nombre d’inscriptions confirmées
        UC->>UC: Construire PublicHikeResponse
    end
```

### UC02 · Enregistrer un randonneur

#### Niveau 1

```mermaid
sequenceDiagram
    actor V as Visiteur
    participant C as RegisterHikerImplementation
    participant H as HikersFacade
    participant I as IdentityFacade
    V->>C: registerHiker(query)
    C->>H: checkInvitation(code) et prepareWaiver(...)
    alt Demande valide et courriel unique
        C->>I: prepareAccount(email, hachage)
        I-->>C: compte préparé
        C->>H: prepareHiker(accountId, email, naissance, profil, décharge)
        H-->>C: profil préparé
        C->>I: save(compte)
        C->>H: save(profil)
        C->>I: announceRegistration(compte, instant)
        C->>H: announceRegistration(profil, instant)
        C-->>V: hikerId
    else Demande invalide ou courriel déjà utilisé
        C-->>V: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    actor V as Visiteur
    participant C as RegisterHikerImplementation
    participant H as HikersFacade
    participant IC as InvitationCodes
    participant I as IdentityFacade
    participant P as PasswordHasher
    participant AR as AccountRepository
    participant AF as AccountFactory
    participant HF as HikerFactory
    participant HR as HikerRepository
    participant E as DomainEventEmitter
    V->>C: registerHiker(query)
    C->>H: checkInvitation(code)
    H->>IC: isValid(code)
    IC-->>H: validité
    break Invitation invalide
        H-->>C: DomainRejection
        C-->>V: Demande refusée
    end
    C->>C: Valider le mot de passe et construire PersonalProfile
    break Mot de passe ou profil invalide
        C-->>V: DomainRejection
    end
    C->>H: prepareWaiver(naissance, date locale, acceptation, tuteur, instant)
    H-->>C: LiabilityWaiver ou DomainRejection
    break Décharge ou date de naissance invalide
        C-->>V: DomainRejection
    end
    C->>I: prepareAccount(email, fonction de hachage)
    I->>I: Construire EmailAddress normalisé
    I->>AR: findByEmail(email)
    AR-->>I: compte existant ou absence
    alt Courriel invalide ou déjà utilisé
        C-->>V: DomainRejection
    else Demande valide
        I->>C: Évaluer la fonction de hachage
        C->>P: hash(password)
        P-->>C: PasswordCredential
        C-->>I: Résultat de la fonction
        I->>AF: create(email, credential)
        AF-->>I: Account
        I-->>C: Account
        C->>H: prepareHiker(accountId, email, naissance, profil, décharge)
        H->>HF: create(accountId, email, naissance, profil, décharge)
        HF-->>H: Hiker avec adhésion ACTIVE
        H-->>C: Hiker
        C->>I: save(account)
        I->>AR: save(account)
        C->>H: save(hiker)
        H->>HR: save(hiker)
        C->>I: announceRegistration(account, instant)
        I->>E: emit(AccountRegistered)
        C->>H: announceRegistration(hiker, instant)
        H->>E: emit(HikerRegistered)
        C-->>V: hikerId
    end
```

### UC05 · S’inscrire à une randonnée

#### Niveau 1

```mermaid
sequenceDiagram
    actor R as Randonneur
    participant U as SignUpForHikeImplementation
    participant S as CurrentSession
    participant P as HikersFacade
    participant H as HikesFacade
    participant I as RegistrationsFacade
    participant N as NotificationsFacade

    R->>U: signUpForHike(hikeId)
    U->>S: account()
    U->>P: find(accountId)
    U->>H: withHike(hikeId)
    U->>I: signUp(hike, hiker, now)
    alt Conditions remplies
        I-->>U: Inscription, position éventuelle, places restantes
        U->>H: recordCapacity(hike, places restantes, hikerId, now)
        U->>N: signUp(hike, hiker, registrationId, position, now)
        U-->>R: ID, statut et position éventuelle
    else Demande invalide
        U-->>R: Erreur de domaine
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as SignUpForHikeImplementation
    participant S as CurrentSession
    participant P as HikersFacade
    participant PD as HikerRepository
    participant H as HikesFacade
    participant HD as HikeRepository
    participant X as Hike
    participant I as RegistrationsFacade
    participant ID as RegistrationRepository
    participant F as RegistrationFactory
    participant E as DomainEventEmitter
    participant N as NotificationsFacade
    participant ND as NotificationRepository
    participant NF as NotificationFactory
    participant L as NotificationDelivery

    U->>S: account()
    break Session absente
        U-->>U: DomainRejection
    end
    U->>P: find(accountId)
    P->>PD: find(accountId)
    break Randonneur inconnu
        U-->>U: DomainRejection
    end
    U->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    break Randonnée inconnue
        H-->>U: DomainRejection
    end
    Note over U,H: Le traitement utilise le verrou de HikesFacade.
    U->>I: signUp(hike, hiker, now)
    I->>X: isRegistrationOpen(now)
    I->>I: Vérifier que le randonneur ne mène pas la randonnée, puis vérifier adhésion et difficulté
    break Inscription fermée, rôle, adhésion ou difficulté incompatible
        I-->>U: DomainRejection
    end
    I->>ID: findByHike(hikeId)
    I->>I: Vérifier l'unicité et calculer les places
    break Inscription active déjà existante
        I-->>U: DomainRejection
    end
    alt Place disponible
        I->>F: create(hikeId, hikerId, CONFIRMED, now)
    else Randonnée complète
        I->>I: Calculer la position
        I->>F: create(hikeId, hikerId, WAITLISTED, now)
    end
    I->>ID: save(registration)
    I->>E: emit(RegistrationCreated)
    I-->>U: RegistrationPlacement
    U->>H: recordCapacity(hike, places restantes, hikerId, now)
    H->>X: recordCapacity(places restantes, hikerId, now)
    opt Le statut change
        H->>HD: save(hike modifiée)
        H->>E: emit(HikeStatusChanged)
    end
    U->>N: signUp(hike, hiker, registrationId, position, now)
    N->>ND: find(clé de notification)
    N->>NF: create(clé, contenu)
    N->>ND: save(notification en attente)
    N->>E: emit(NotificationQueued)
    N->>L: send(notification)
    opt Livraison réussie
        N->>ND: save(notification envoyée)
        N->>E: emit(NotificationSent)
    end
```

### UC06 · Annuler une inscription

#### Niveau 1

```mermaid
sequenceDiagram
    actor R as Randonneur
    participant U as CancelSignUpImplementation
    participant S as CurrentSession
    participant I as RegistrationsFacade
    participant H as HikesFacade
    participant P as HikersFacade
    participant N as NotificationsFacade

    R->>U: cancelSignUp(registrationId)
    U->>S: account()
    U->>I: find(registrationId)
    U->>H: withHike(hikeId)
    U->>I: cancel(hike, registrationId, accountId, now)
    alt Retrait autorisé
        I-->>U: Promotion éventuelle et places restantes
        U->>H: recordCapacity(hike, places restantes, accountId, now)
        opt Une inscription est promue
            U->>P: find(promoted.hikerId)
            U->>N: promotion(hike, hiker, promoted.id, now)
        end
        U-->>R: Retrait enregistré
    else Demande invalide
        U-->>R: Erreur de domaine
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as CancelSignUpImplementation
    participant S as CurrentSession
    participant I as RegistrationsFacade
    participant ID as RegistrationRepository
    participant H as HikesFacade
    participant HD as HikeRepository
    participant X as Hike
    participant R as Registration
    participant E as DomainEventEmitter
    participant P as HikersFacade
    participant PD as HikerRepository
    participant N as NotificationsFacade
    participant ND as NotificationRepository
    participant NF as NotificationFactory
    participant L as NotificationDelivery

    U->>S: account()
    break Session absente
        U-->>U: DomainRejection
    end
    U->>I: find(registrationId)
    I->>ID: find(registrationId)
    break Inscription inconnue
        U-->>U: DomainRejection
    end
    U->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    Note over U,H: Le traitement utilise le verrou de HikesFacade.
    U->>I: cancel(hike, registrationId, accountId, now)
    I->>X: isRegistrationOpen(now)
    break Inscriptions fermées
        I-->>U: DomainRejection
    end
    I->>ID: find(registrationId)
    I->>I: Vérifier le propriétaire
    break Inscription inconnue ou appartenant à un autre compte
        I-->>U: DomainRejection
    end
    I->>R: cancel()
    break Inscription déjà annulée
        R-->>I: DomainRejection
        I-->>U: DomainRejection
    end
    I->>ID: save(inscription annulée)
    I->>E: emit(RegistrationStatusChanged)
    opt Une place confirmée a été libérée
        I->>ID: findByHike(hikeId)
        opt Une inscription est en attente
            I->>R: promote() sur la première inscription en attente
            I->>ID: save(inscription promue)
            I->>E: emit(RegistrationStatusChanged)
        end
    end
    I->>ID: findByHike(hikeId) pour recalculer la capacité
    I-->>U: RegistrationWithdrawal
    U->>H: recordCapacity(hike, places restantes, accountId, now)
    H->>X: recordCapacity(places restantes, accountId, now)
    opt Le statut change
        H->>HD: save(hike modifiée)
        H->>E: emit(HikeStatusChanged)
    end
    opt Une inscription a été promue
        U->>P: find(promoted.hikerId)
        P->>PD: find(promoted.hikerId)
        U->>N: promotion(hike, hiker, promoted.id, now)
        N->>ND: find(clé de notification)
        N->>NF: create(clé, contenu)
        N->>ND: save(notification en attente)
        N->>E: emit(NotificationQueued)
        N->>L: send(notification)
        opt Livraison réussie
            N->>ND: save(notification envoyée)
            N->>E: emit(NotificationSent)
        end
    end
```

### UC07 · Modifier ses informations personnelles

#### Niveau 1

```mermaid
sequenceDiagram
    actor R as Randonneur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    R->>C: updateHikerProfile(query)
    C->>S: account()
    S-->>C: compte de session
    alt Propriétaire et profil valide
        C->>F: updateProfile(hikerId, profil, instant)
        C-->>R: succès
    else Session absente, autre propriétaire ou profil invalide
        C-->>R: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    actor R as Randonneur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    R->>C: updateHikerProfile(query)
    C->>S: account()
    S-->>C: compte de session
    C->>C: Vérifier la propriété et construire PersonalProfile
    alt Requête autorisée et valeurs valides
        C->>F: updateProfile(hikerId, profil, instant)
        F->>D: find(hikerId)
        D-->>F: Hiker ou absence
        alt Profil trouvé
            F->>H: withProfile(profil)
            H-->>F: état résultant
            opt Valeurs modifiées
                F->>D: save(hiker)
                F->>E: emit(HikerProfileUpdated)
            end
        else Profil inconnu
            F-->>C: DomainRejection
        end
    else Requête refusée
        C-->>R: DomainRejection
    end
```

### UC07 · Modifier le statut d’adhésion

#### Niveau 1

```mermaid
sequenceDiagram
    actor A as Administrateur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    A->>C: updateMembershipStatus(query)
    C->>S: account()
    S-->>C: compte et droit administratif
    alt Administrateur autorisé
        C->>F: updateMembership(hikerId, statut, adminId, instant)
    else Session sans droit administratif
        C-->>A: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    actor A as Administrateur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    A->>C: updateMembershipStatus(query)
    C->>S: account()
    S-->>C: compte et droit administratif
    alt Administrateur autorisé
        C->>F: updateMembership(hikerId, statut, adminId, instant)
        F->>D: find(hikerId)
        D-->>F: Hiker ou absence
        alt Profil trouvé
            F->>H: withMembership(statut)
            H-->>F: état résultant
            opt Statut modifié
                F->>D: save(hiker)
                F->>E: emit(HikerMembershipUpdated)
            end
        else Profil inconnu
            F-->>C: DomainRejection
        end
    else Session sans droit administratif
        C-->>A: DomainRejection
    end
```

### UC07 · Approuver un organisateur

#### Niveau 1

```mermaid
sequenceDiagram
    actor A as Administrateur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    A->>C: approveOrganizer(query)
    C->>S: account()
    S-->>C: compte et droit administratif
    alt Administrateur autorisé et données valides
        C->>F: approveOrganizer(hikerId, certificat, adminId, instant)
    else Session sans droit administratif ou certificat invalide
        C-->>A: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    actor A as Administrateur
    participant C as UpdateHikerImplementation
    participant S as CurrentSession
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    A->>C: approveOrganizer(query)
    C->>S: account()
    S-->>C: compte et droit administratif
    C->>C: Vérifier le rôle et construire OrganizerCertification
    alt Administrateur autorisé et données valides
        C->>F: approveOrganizer(hikerId, certificat, adminId, instant)
        F->>D: find(hikerId)
        D-->>F: Hiker ou absence
        alt Profil trouvé
            F->>H: withCertification(certificat)
            H-->>F: état résultant
            opt Certification modifiée
                F->>D: save(hiker)
                F->>E: emit(OrganizerApproved)
            end
        else Profil inconnu
            F-->>C: DomainRejection
        end
    else Session sans droit administratif ou certificat invalide
        C-->>A: DomainRejection
    end
```

### UC08 · Fermer une randonnée (`closeHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor System as Planificateur
    participant UC as CloseHike
    participant HF as HikesFacade
    System->>UC: closeHike(hikeId)
    UC->>HF: close(hikeId, now)
    alt Ouverte ou complète, limite atteinte, début futur
        HF-->>UC: Randonnée fermée par le système
    else Transition inapplicable
        HF-->>UC: Aucune modification
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant UC as CloseHikeImplementation
    participant HF as HikesFacade
    participant D as HikeRepository
    participant H as Hike
    participant E as DomainEventEmitter
    UC->>HF: close(hikeId, now)
    HF->>D: find(hikeId)
    alt Randonnée inconnue
        HF-->>UC: DomainRejection
    else Randonnée trouvée
        D-->>HF: randonnée
        HF->>H: close(now)
        alt Transition applicable
            H-->>HF: copie fermée avec historique et acteur système
            HF->>D: save(copie)
            HF->>E: emit(HikeStatusChanged)
        else Transition inapplicable
            H-->>HF: même randonnée
        end
    end
```

### UC09 · Envoyer un rappel de randonnée (`sendHikeReminder`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor S as Système
    participant UC as SendHikeReminderImplementation
    participant H as HikesFacade
    participant R as RegistrationsFacade
    participant P as HikersFacade
    participant M as WeatherService
    participant N as NotificationsFacade
    S->>UC: sendHikeReminder(hikeId)
    UC->>H: withHike(hikeId)
    H-->>UC: randonnée verrouillée
    alt Randonnée non annulée, rappel dû, départ à venir
        UC->>R: confirmed(hikeId)
        loop Inscription confirmée
            UC->>P: find(hikerId)
        end
        opt Au moins un destinataire
            UC->>M: forecast(point de départ, instant du départ)
            M-->>UC: prévision ou absence
            loop Randonneur confirmé
                UC->>N: reminder(randonnée, randonneur, prévision, now)
            end
        end
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant UC as SendHikeReminderImplementation
    participant H as HikesFacade
    participant HD as HikeRepository
    participant R as RegistrationsFacade
    participant RD as RegistrationRepository
    participant P as HikersFacade
    participant PD as HikerRepository
    participant M as WeatherService
    participant N as NotificationsFacade
    participant ND as NotificationRepository
    participant NF as NotificationFactory
    participant C as EmailService
    participant E as DomainEventEmitter
    UC->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    HD-->>H: Hike
    H-->>UC: Hike
    alt Randonnée non annulée, rappel dû, départ à venir
        UC->>R: confirmed(hikeId)
        R->>RD: findByHike(hikeId)
        R-->>UC: inscriptions confirmées
        loop Inscription confirmée
            UC->>P: find(hikerId)
            P->>PD: find(hikerId)
            P-->>UC: Hiker
        end
        opt Au moins un destinataire
            UC->>M: forecast(meetingPoint, startAt)
            M-->>UC: NONE, RAIN, SNOW ou null
            loop Par destinataire
                UC->>N: reminder(hike, hiker, forecast, now)
                N->>N: Composer le courriel et ajouter l’avertissement si nécessaire
                N->>ND: find(clé du rappel)
                opt Message absent
                    N->>NF: create(clé, contenu)
                    NF-->>N: Notification PENDING
                    N->>ND: save(notification)
                    N->>E: emit(NotificationQueued)
                end
                opt Message en attente
                    N->>C: send(notification)
                    alt Accepté
                        N->>ND: save(notification SENT)
                        N->>E: emit(NotificationSent)
                    else Indisponible
                        Note over N,ND: Le rappel reste PENDING pour une nouvelle invocation de la commande
                    end
                end
            end
        end
    end
```

### UC10 · Créer une randonnée (`createHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor Organizer as Organisateur
    participant UC as CreateHike
    participant H as HikersFacade
    participant CCN as NccTrailService
    participant T as TrailsFacade
    participant R as HikesFacade
    Organizer->>UC: createHike(demande)
    UC->>H: find(accountId)
    alt Session avec certification approuvée
        UC->>CCN: find(trailId)
        opt Catalogue temporairement indisponible
            UC->>T: cached(trailId)
        end
        UC->>T: forHike(trailId, date, données)
        opt Sentier admissible et certification suffisante
            UC->>R: create(organizerId, plan, sentier, now)
            R-->>UC: randonnée ouverte
        end
    end
    UC-->>Organizer: identifiant ou refus
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant UC as CreateHikeImplementation
    participant S as CurrentSession
    participant HH as HikersFacade
    participant HP as HikerRepository
    participant NCC as NccTrailService
    participant T as TrailsFacade
    participant TR as TrailRepository
    participant C as OrganizerCertification
    participant HF as HikesFacade
    participant P as HikePlan
    participant F as HikeFactory
    participant D as HikeRepository
    participant E as DomainEventEmitter
    UC->>S: account()
    break Session absente
        UC-->>UC: DomainRejection
    end
    UC->>HH: find(accountId)
    HH->>HP: find(accountId)
    HH-->>UC: certification approuvée si présente
    break Certification absente
        UC-->>UC: DomainRejection
    end
    UC->>NCC: find(trailId)
    alt Panne temporaire
        UC->>T: cached(trailId)
        T->>TR: find(trailId)
        TR-->>T: données locales vérifiées si présentes
        T-->>UC: trail ou null
    else Catalogue disponible
        NCC-->>UC: trail ou null
    end
    UC->>T: forHike(trailId, date, trail)
    T-->>UC: TrailSnapshot ou DomainRejection
    break Sentier non admissible
        UC-->>UC: DomainRejection
    end
    UC->>C: covers(date, difficulté)
    break Certification insuffisante
        UC-->>UC: DomainRejection
    end
    UC->>HF: create(organizerId, plan, snapshot, now)
    HF->>P: validateAt(now)
    alt Plan valide
        HF->>F: create(organizerId, plan, snapshot, now)
        F-->>HF: randonnée ouverte avec historique initial
        HF->>D: save(hike)
        HF->>E: emit(HikeCreated)
        HF-->>UC: randonnée créée
    else Plan invalide
        HF-->>UC: DomainRejection
    end
```

### UC11 · Annuler une randonnée (`cancelHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor A as Organisateur ou administrateur
    participant UC as CancelHikeImplementation
    participant S as CurrentSession
    participant H as HikesFacade
    participant R as RegistrationsFacade
    participant P as HikersFacade
    participant N as NotificationsFacade
    A->>UC: cancelHike(hikeId, motif)
    UC->>S: account()
    UC->>H: withHike(hikeId)
    alt Acteur autorisé et demande admissible
        UC->>R: active(hikeId)
        loop Inscription active
            UC->>P: find(hikerId)
        end
        UC->>H: cancel(hike, motif, acteur, now)
        UC->>R: cancelAll(hikeId, acteur, now)
        loop Inscription annulée par cette commande
            UC->>N: cancellation(hike, randonneur, inscription, motif, now)
        end
    else Demande refusée
        UC-->>A: Erreur de domaine
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant UC as CancelHikeImplementation
    participant S as CurrentSession
    participant H as HikesFacade
    participant HD as HikeRepository
    participant O as Hike
    participant R as RegistrationsFacade
    participant RD as RegistrationRepository
    participant I as Registration
    participant P as HikersFacade
    participant PD as HikerRepository
    participant N as NotificationsFacade
    participant ND as NotificationRepository
    participant NF as NotificationFactory
    participant C as EmailService
    participant E as DomainEventEmitter
    UC->>S: account()
    break Session absente
        UC-->>UC: DomainRejection
    end
    UC->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    H-->>UC: Hike
    UC->>UC: Vérifier acteur et normaliser le motif
    break Acteur sans droit d'annulation
        UC-->>UC: DomainRejection
    end
    UC->>R: active(hikeId)
    R->>RD: findByHike(hikeId)
    R-->>UC: inscriptions confirmées et en attente
    loop Inscription active
        UC->>P: find(hikerId)
        P->>PD: find(hikerId)
        P-->>UC: Hiker ou absence
        break Randonneur inconnu
            UC-->>UC: DomainRejection
        end
    end
    UC->>H: cancel(hike, motif, acteur, now)
    H->>O: cancel(motif, acteur, now)
    alt Annulation valide
        O-->>H: Hike CANCELLED et historique
        H->>HD: save(hike)
        H->>E: emit(HikeStatusChanged)
        UC->>R: cancelAll(hikeId, acteur, now)
        R->>RD: findByHike(hikeId)
        loop Inscription active
            R->>I: cancel()
            R->>RD: save(inscription CANCELLED)
            R->>E: emit(RegistrationStatusChanged)
        end
        loop Inscription annulée
            UC->>N: cancellation(hike, hiker, registrationId, motif, now)
            N->>ND: find(clé de notification)
            opt Message absent
                N->>NF: create(clé, contenu)
                N->>ND: save(notification PENDING)
                N->>E: emit(NotificationQueued)
            end
            opt Message en attente
                N->>C: send(notification)
                opt Courriel accepté
                    N->>ND: save(notification SENT)
                    N->>E: emit(NotificationSent)
                end
            end
        end
    else Randonnée annulée, début atteint ou motif vide
        O-->>UC: Erreur de domaine
    end
```

## 7. Déclaration d’utilisation de l’IA générative

OpenAI Codex (GPT-6) a servi à implémenter les commandes Kotlin, les définitions d’étapes Cucumber et les stubs de test à partir de la conception fournie par l’équipe. La consigne était de respecter les interfaces et les contrats existants. L’équipe a vérifié le résultat en relisant le code et en exécutant les contrats avec Gradle.

## 8. Références

- Groupe 13, conception initiale et règles fonctionnelles du CAR-HMS. [Rapport du livrable 1](rapport-livrable1.md)
- Énoncé `Livrable 2 · Domaine`, SEG 3502, automne 2026.
- Exemple d’architecture cité dans l’énoncé, branche `uc_realization`. [Auction System Tutorials](https://github.com/SEG3102Fall2026/auction-system-tutorials/tree/uc_realization)
- Documentation du moteur de contrats et de la syntaxe des diagrammes. [Cucumber JVM](https://cucumber.io/docs/installation/java/) · [Mermaid](https://mermaid.js.org/intro/)
