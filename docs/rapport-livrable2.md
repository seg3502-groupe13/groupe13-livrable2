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

Le stéréotype `entité-racine` désigne la racine d’un agrégat. Les losanges ouverts représentent ses agrégations internes. Les flèches pointillées nomment les références par identifiant et les nombres indiquent les multiplicités. Les énumérations et les événements sont des valeurs.

### Randonnées (`hikes`)

```mermaid
classDiagram
    class Hike {
        <<entité-racine>>
        id
    }
    class HikePlan {
        <<objet-valeur>>
        startAt
        registrationDeadline
        capacity
    }
    class TrailSnapshot {
        <<objet-valeur>>
    }
    class HikeStatusChange {
        <<objet-valeur>>
        occurredAt
        reason?
    }
    class HikeStatus {
        <<objet-valeur>>
    }
    class HikeDifficulty {
        <<objet-valeur>>
    }
    class HikeCreated {
        <<événement-valeur>>
    }
    class HikeStatusChanged {
        <<événement-valeur>>
    }
    class Hiker {
        <<entité-racine>>
    }
    class Trail {
        <<entité-racine>>
    }
    class Account {
        <<entité-racine>>
    }

    Hike "1" o-- "1" HikePlan
    Hike "1" o-- "1" TrailSnapshot
    Hike "1" o-- "1..*" HikeStatusChange : history
    TrailSnapshot "0..*" --> "1" HikeDifficulty : difficulty
    HikeStatusChange "0..*" --> "1" HikeStatus : status
    HikeCreated "0..1" ..> "1" Hike : hikeId
    HikeStatusChanged "0..1" --> "1" HikeStatusChange : change
    Hike "0..*" ..> "1" Hiker : organizerId
    TrailSnapshot "0..*" ..> "1" Trail : trailId
    HikeStatusChange "0..*" ..> "0..1" Account : actorId
```

`actorId` peut aussi désigner le système.

### Sentiers (`trails`)

```mermaid
classDiagram
    class Trail {
        <<entité-racine>>
        id
        inNationalCapitalRegion
        hikingPermitted
    }
    class TrailSeason {
        <<objet-valeur>>
        from
        through
    }
    class TrailSnapshot {
        <<objet-valeur>>
    }

    Trail "1" o-- "0..*" TrailSeason : seasons
    TrailSnapshot "0..*" ..> "1" Trail : trailId
```

### Randonneurs (`hikers`)

```mermaid
classDiagram
    class Hiker {
        <<entité-racine>>
        id
        email
        dateOfBirth
        MembershipStatus membershipStatus
    }
    class PersonalProfile {
        <<objet-valeur>>
        SkillLevel skillLevel
    }
    class Address {
        <<objet-valeur>>
    }
    class EmergencyContact {
        <<objet-valeur>>
    }
    class SkillLevel {
        <<objet-valeur>>
    }
    class MembershipStatus {
        <<objet-valeur>>
    }
    class LiabilityWaiver {
        <<objet-valeur>>
        acceptedAt
        legalGuardianName?
    }
    class OrganizerCertification {
        <<objet-valeur>>
        issuedOn
        expiresOn
        maximumDifficulty
    }
    class Account {
        <<entité-racine>>
    }

    Hiker "1" o-- "1" PersonalProfile
    PersonalProfile "1" o-- "1" Address
    PersonalProfile "1" o-- "1" EmergencyContact
    Hiker "1" o-- "1" LiabilityWaiver
    Hiker "1" o-- "0..1" OrganizerCertification
    Hiker "0..1" ..> "1" Account : id
```

Les événements `HikerRegistered`, `HikerProfileUpdated`, `HikerMembershipUpdated` et `OrganizerApproved` portent l’identifiant du randonneur.

### Identité (`identity`)

```mermaid
classDiagram
    class Account {
        <<entité-racine>>
        id
    }
    class EmailAddress {
        <<objet-valeur>>
    }
    class PasswordCredential {
        <<objet-valeur>>
    }
    class SessionAccount {
        <<objet-valeur>>
        isAdministrator
    }

    Account "1" o-- "1" EmailAddress
    Account "1" o-- "1" PasswordCredential
    SessionAccount "0..*" ..> "1" Account : accountId
```

L’événement `AccountRegistered` porte l’identifiant du compte.

### Inscriptions (`registrations`)

```mermaid
classDiagram
    class Registration {
        <<entité-racine>>
        id
        registeredAt
    }
    class RegistrationStatus {
        <<objet-valeur>>
    }
    class RegistrationCreated {
        <<événement-valeur>>
    }
    class RegistrationStatusChanged {
        <<événement-valeur>>
    }
    class Hike {
        <<entité-racine>>
    }
    class Hiker {
        <<entité-racine>>
    }

    Registration "0..*" --> "1" RegistrationStatus : status
    Registration "0..*" ..> "1" Hike : hikeId
    Registration "0..*" ..> "1" Hiker : hikerId
    RegistrationCreated "0..1" ..> "1" Registration : registrationId
    RegistrationStatusChanged "0..*" ..> "1" Registration : registrationId
```

### Notifications (`notifications`)

```mermaid
classDiagram
    class Notification {
        <<entité-racine>>
        id
    }
    class NotificationKey {
        <<objet-valeur>>
    }
    class MessageContent {
        <<objet-valeur>>
        recipientEmail
        subject
        body
    }
    class DeliveryStatus {
        <<objet-valeur>>
    }
    class NotificationKind {
        <<objet-valeur>>
    }
    class Precipitation {
        <<objet-valeur>>
    }
    class NotificationQueued {
        <<événement-valeur>>
    }
    class NotificationSent {
        <<événement-valeur>>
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
    Notification "0..*" --> "1" DeliveryStatus : status
    NotificationKey "0..*" --> "1" NotificationKind : kind
    NotificationKey "0..*" ..> "1" Hike : hikeId
    NotificationKey "0..*" ..> "1" Hiker : hikerId
    NotificationKey "0..*" ..> "0..1" Registration : registrationId
    NotificationQueued "0..1" ..> "1" Notification : notificationId
    NotificationSent "0..1" ..> "1" Notification : notificationId
```

`Precipitation` intervient dans la composition du courriel de rappel.

### Rapports (`reporting`)

```mermaid
classDiagram
    class ReportPeriod {
        <<objet-valeur>>
        start
        end
    }
    class TrailHikeUsage {
        <<objet-valeur>>
        startDate
        cancelled
        confirmedParticipants
    }
    class TrailUsageReport {
        <<objet-valeur>>
        hikes
        participants
        cancelledHikes
    }
```

`TrailUsageSource.forTrail(trailId)` fournit les observations utilisées pour calculer ces valeurs.

## 6. Réalisations de cas d’utilisation

Le niveau 1 montre les appels de la commande aux façades. Le niveau 2 montre les objets, les dépôts, les fabriques et les événements. Les commandes utilisateur obtiennent l’identité de l’acteur auprès de la session.

### UC01 · Parcourir les randonnées (`browseHikes`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor V as Visiteur ou randonneur
    V->>BrowseHikes: browseHikes(filtres)
    opt Randonneur connecté
        BrowseHikes->>HikersFacade: find(accountId)
    end
    BrowseHikes->>HikesFacade: all()
    BrowseHikes->>BrowseHikes: Filtrer et trier les randonnées
    loop Randonnée retenue
        BrowseHikes->>HikersFacade: find(organizerId)
        BrowseHikes->>RegistrationsFacade: confirmedCount(hikeId)
    end
    BrowseHikes-->>V: Résultats
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as BrowseHikesImplementation
    U->>CurrentSession: account()
    opt Randonneur connecté
        U->>HikersFacade: find(accountId)
        HikersFacade->>HikerRepository: find(accountId)
    end
    U->>HikesFacade: all()
    HikesFacade->>HikeRepository: all()
    loop Randonnée
        U->>Hike: isRegistrationOpen(now)
    end
    U->>U: Filtrer et trier par début puis ID
    loop Randonnée retenue
        U->>HikersFacade: find(organizerId)
        HikersFacade->>HikerRepository: find(organizerId)
        U->>RegistrationsFacade: confirmedCount(hikeId)
        RegistrationsFacade->>RegistrationRepository: findByHike(hikeId)
        U->>U: Construire PublicHikeResponse
    end
```

### UC02 · Enregistrer un randonneur

#### Niveau 1

```mermaid
sequenceDiagram
    actor V as Visiteur
    V->>RegisterHiker: registerHiker(query)
    RegisterHiker->>HikersFacade: Vérifier l’invitation et préparer la décharge
    RegisterHiker->>IdentityFacade: prepareAccount(email, hachage)
    break Demande invalide ou courriel utilisé
        RegisterHiker-->>V: DomainRejection
    end
    RegisterHiker->>HikersFacade: prepareHiker(...)
    RegisterHiker->>IdentityFacade: save(compte)
    RegisterHiker->>HikersFacade: save(profil)
    RegisterHiker-->>V: hikerId
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as RegisterHikerImplementation
    U->>HikersFacade: checkInvitation(code)
    HikersFacade->>InvitationCodes: isValid(code)
    U->>U: Valider le mot de passe et le profil
    U->>HikersFacade: prepareWaiver(...)
    break Invitation, profil, décharge ou mot de passe invalide
        U-->>U: DomainRejection
    end
    U->>IdentityFacade: prepareAccount(email, fonction de hachage)
    IdentityFacade->>AccountRepository: findByEmail(courriel normalisé)
    break Courriel invalide ou utilisé
        IdentityFacade-->>U: DomainRejection
    end
    IdentityFacade->>U: Évaluer la fonction de hachage
    U->>PasswordHasher: hash(password)
    U-->>IdentityFacade: PasswordCredential
    IdentityFacade->>AccountFactory: create(email, credential)
    U->>HikersFacade: prepareHiker(...)
    HikersFacade->>HikerFactory: create(profil actif)
    U->>IdentityFacade: save(compte)
    IdentityFacade->>AccountRepository: save(compte)
    U->>HikersFacade: save(profil)
    HikersFacade->>HikerRepository: save(profil)
    U->>IdentityFacade: announceRegistration(compte, now)
    IdentityFacade->>DomainEventEmitter: emit(AccountRegistered)
    U->>HikersFacade: announceRegistration(profil, now)
    HikersFacade->>DomainEventEmitter: emit(HikerRegistered)
```

### UC05 · S’inscrire à une randonnée

#### Niveau 1

```mermaid
sequenceDiagram
    actor R as Randonneur
    R->>SignUpForHike: signUpForHike(hikeId)
    SignUpForHike->>HikersFacade: find(accountId)
    SignUpForHike->>HikesFacade: withHike(hikeId)
    SignUpForHike->>RegistrationsFacade: signUp(hike, hiker, now)
    break Demande invalide
        SignUpForHike-->>R: DomainRejection
    end
    SignUpForHike->>HikesFacade: recordCapacity(...)
    SignUpForHike->>NotificationsFacade: signUp(...)
    SignUpForHike-->>R: ID, statut et position éventuelle
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as SignUpForHikeImplementation
    U->>CurrentSession: account()
    break Session absente
        U-->>U: DomainRejection
    end
    U->>HikersFacade: find(accountId)
    HikersFacade->>HikerRepository: find(accountId)
    U->>HikesFacade: withHike(hikeId)
    HikesFacade->>HikeRepository: find(hikeId)
    U->>RegistrationsFacade: signUp(hike, hiker, now)
    RegistrationsFacade->>Hike: isRegistrationOpen(now)
    RegistrationsFacade->>RegistrationRepository: findByHike(hikeId)
    break Échéance, organisateur, adhésion, difficulté ou doublon
        RegistrationsFacade-->>U: DomainRejection
    end
    RegistrationsFacade->>RegistrationsFacade: Confirmer si place libre, sinon calculer la position
    RegistrationsFacade->>RegistrationFactory: create(hikeId, hikerId, statut, now)
    RegistrationsFacade->>RegistrationRepository: save(inscription)
    RegistrationsFacade->>DomainEventEmitter: emit(RegistrationCreated)
    U->>HikesFacade: recordCapacity(...)
    HikesFacade->>Hike: recordCapacity(...)
    opt Changement de statut
        HikesFacade->>HikeRepository: save(randonnée)
        HikesFacade->>DomainEventEmitter: emit(HikeStatusChanged)
    end
    U->>NotificationsFacade: signUp(...)
    NotificationsFacade->>NotificationRepository: find(clé)
    NotificationsFacade->>NotificationFactory: create(clé, contenu)
    NotificationsFacade->>NotificationRepository: save(notification en attente)
    NotificationsFacade->>DomainEventEmitter: emit(NotificationQueued)
    NotificationsFacade->>NotificationDelivery: send(notification)
    opt Courriel accepté
        NotificationsFacade->>NotificationRepository: save(notification envoyée)
        NotificationsFacade->>DomainEventEmitter: emit(NotificationSent)
    end
```

### UC06 · Annuler une inscription

#### Niveau 1

```mermaid
sequenceDiagram
    actor R as Randonneur
    R->>CancelSignUp: cancelSignUp(registrationId)
    CancelSignUp->>RegistrationsFacade: find(registrationId)
    CancelSignUp->>HikesFacade: withHike(hikeId)
    CancelSignUp->>RegistrationsFacade: cancel(...)
    break Retrait interdit
        CancelSignUp-->>R: DomainRejection
    end
    CancelSignUp->>HikesFacade: recordCapacity(...)
    opt Promotion
        CancelSignUp->>HikersFacade: find(promoted.hikerId)
        CancelSignUp->>NotificationsFacade: promotion(...)
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as CancelSignUpImplementation
    U->>CurrentSession: account()
    break Session absente
        U-->>U: DomainRejection
    end
    U->>RegistrationsFacade: find(registrationId)
    RegistrationsFacade->>RegistrationRepository: find(registrationId)
    U->>HikesFacade: withHike(hikeId)
    HikesFacade->>HikeRepository: find(hikeId)
    U->>RegistrationsFacade: cancel(...)
    RegistrationsFacade->>Hike: isRegistrationOpen(now)
    RegistrationsFacade->>RegistrationRepository: find(registrationId)
    break Échéance, inscription inactive ou autre propriétaire
        RegistrationsFacade-->>U: DomainRejection
    end
    RegistrationsFacade->>Registration: cancel()
    RegistrationsFacade->>RegistrationRepository: save(inscription annulée)
    RegistrationsFacade->>DomainEventEmitter: emit(RegistrationStatusChanged)
    opt Place confirmée libérée
        RegistrationsFacade->>RegistrationRepository: findByHike(hikeId)
        opt Liste d’attente
            RegistrationsFacade->>Registration: promote() sur la première inscription
            RegistrationsFacade->>RegistrationRepository: save(inscription promue)
            RegistrationsFacade->>DomainEventEmitter: emit(RegistrationStatusChanged)
        end
    end
    RegistrationsFacade->>RegistrationRepository: findByHike(hikeId) pour recompter les places
    U->>HikesFacade: recordCapacity(...)
    HikesFacade->>Hike: recordCapacity(...)
    opt Changement de statut
        HikesFacade->>HikeRepository: save(randonnée)
        HikesFacade->>DomainEventEmitter: emit(HikeStatusChanged)
    end
    opt Promotion
        U->>HikersFacade: find(promoted.hikerId)
        HikersFacade->>HikerRepository: find(promoted.hikerId)
        U->>NotificationsFacade: promotion(...)
        NotificationsFacade->>NotificationRepository: find(clé)
        NotificationsFacade->>NotificationFactory: create(clé, contenu)
        NotificationsFacade->>NotificationRepository: save(notification en attente)
        NotificationsFacade->>DomainEventEmitter: emit(NotificationQueued)
        NotificationsFacade->>NotificationDelivery: send(notification)
        opt Courriel accepté
            NotificationsFacade->>NotificationRepository: save(notification envoyée)
            NotificationsFacade->>DomainEventEmitter: emit(NotificationSent)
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
    alt Propriétaire et profil valide
        C->>F: updateProfile(id, profil, instant)
    else Requête rejetée
        C-->>R: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant C as UpdateHikerImplementation
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    C->>F: updateProfile(id, profil, instant)
    F->>D: find(id)
    break Profil inconnu
        F-->>C: DomainRejection
    end
    F->>H: withProfile(profil)
    opt Profil modifié
        F->>D: save(hiker)
        F->>E: emit(HikerProfileUpdated)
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
    alt Droit administratif
        C->>F: updateMembership(id, statut, adminId, instant)
    else Droit absent
        C-->>A: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant C as UpdateHikerImplementation
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    C->>F: updateMembership(id, statut, adminId, instant)
    F->>D: find(id)
    break Profil inconnu
        F-->>C: DomainRejection
    end
    F->>H: withMembership(statut)
    opt Statut modifié
        F->>D: save(hiker)
        F->>E: emit(HikerMembershipUpdated)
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
    alt Droit administratif et certificat valide
        C->>F: approveOrganizer(id, certificat, adminId, instant)
    else Requête rejetée
        C-->>A: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant C as UpdateHikerImplementation
    participant F as HikersFacade
    participant D as HikerRepository
    participant H as Hiker
    participant E as DomainEventEmitter
    C->>F: approveOrganizer(id, certificat, adminId, instant)
    F->>D: find(id)
    break Profil inconnu
        F-->>C: DomainRejection
    end
    F->>H: withCertification(certificat)
    opt Certification modifiée
        F->>D: save(hiker)
        F->>E: emit(OrganizerApproved)
    end
```

### UC08 · Fermer une randonnée (`closeHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor P as Planificateur
    participant C as CloseHikeImplementation
    participant F as HikesFacade
    P->>C: closeHike(id)
    C->>F: close(id, instant)
    Note over F: Ferme à l’échéance si ouverte ou complète et non commencée.
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant C as CloseHikeImplementation
    participant F as HikesFacade
    participant D as HikeRepository
    participant H as Hike
    participant E as DomainEventEmitter
    C->>F: close(id, instant)
    F->>D: find(id)
    break Randonnée inconnue
        F-->>C: DomainRejection
    end
    F->>H: close(instant)
    opt Fermeture applicable
        F->>D: save(randonnée fermée avec historique système)
        F->>E: emit(HikeStatusChanged)
    end
```

### UC09 · Envoyer un rappel de randonnée (`sendHikeReminder`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor S as Système
    participant U as Commande
    participant H as HikesFacade
    participant R as RegistrationsFacade
    participant P as HikersFacade
    participant M as WeatherService
    participant N as NotificationsFacade
    S->>U: sendHikeReminder(hikeId)
    U->>H: withHike(hikeId)
    opt Rappel dû, départ à venir et randonnée non annulée
        U->>R: confirmed(hikeId)
        U->>P: find(hikerId) pour chaque confirmé
        opt Destinataires présents
            U->>M: forecast(lieu, départ)
            U->>N: reminder pour chaque destinataire
        end
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as Commande
    participant H as HikesFacade
    participant HD as HikeRepository
    participant R as RegistrationsFacade
    participant RD as RegistrationRepository
    participant P as HikersFacade
    participant PD as HikerRepository
    participant M as WeatherService
    participant N as NotificationsFacade
    participant D as NotificationRepository
    participant F as NotificationFactory
    participant C as EmailService
    participant E as DomainEventEmitter
    U->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    break Annulée, départ atteint ou rappel pas encore dû
        Note over U: Fin de la commande
    end
    U->>R: confirmed(hikeId)
    R->>RD: findByHike(hikeId)
    loop Par inscription confirmée
        U->>P: find(hikerId)
        P->>PD: find(hikerId)
    end
    opt Destinataires présents
        U->>M: forecast(lieu, départ)
        loop Par destinataire
            U->>N: reminder(hike, hiker, prévision, now)
            N->>D: find(clé)
            opt Rappel absent
                N->>F: create(clé, contenu avec alerte si pluie ou neige)
                N->>D: save(PENDING)
                N->>E: emit(NotificationQueued)
            end
            opt Rappel en attente
                N->>C: send(notification)
                opt Envoi accepté
                    N->>D: save(SENT)
                    N->>E: emit(NotificationSent)
                end
            end
        end
    end
```

### UC10 · Créer une randonnée (`createHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor A as Organisateur
    participant U as Commande
    participant S as CurrentSession
    participant P as HikersFacade
    participant C as NccTrailService
    participant T as TrailsFacade
    participant H as HikesFacade
    A->>U: createHike(demande)
    U->>S: account()
    U->>P: find(accountId) si session présente
    opt Organisateur authentifié et certifié
        U->>C: find(trailId)
        opt Panne du service CCN
            U->>T: cached(trailId)
        end
        U->>T: forHike(trailId, date, sentier)
        U->>H: create si sentier et certification admissibles
    end
    U-->>A: Identifiant ou refus
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as Commande
    participant S as CurrentSession
    participant P as HikersFacade
    participant PD as HikerRepository
    participant C as NccTrailService
    participant T as TrailsFacade
    participant TD as TrailRepository
    participant O as OrganizerCertification
    participant H as HikesFacade
    participant V as HikePlan
    participant F as HikeFactory
    participant D as HikeRepository
    participant E as DomainEventEmitter
    U->>S: account()
    break Session absente
        Note over U: DomainRejection
    end
    U->>P: find(accountId)
    P->>PD: find(accountId)
    break Certification absente
        Note over U: DomainRejection
    end
    U->>C: find(trailId)
    opt Panne du service CCN
        U->>T: cached(trailId)
        T->>TD: find(trailId)
    end
    U->>T: forHike(trailId, date, sentier)
    break Sentier non admissible
        Note over U: DomainRejection
    end
    U->>O: covers(date, difficulté)
    break Certification insuffisante
        Note over U: DomainRejection
    end
    U->>H: create(organizerId, plan, instantané, now)
    H->>V: validateAt(now)
    alt Plan valide
        H->>F: create(organizerId, plan, instantané, now)
        H->>D: save(randonnée ouverte)
        H->>E: emit(HikeCreated)
    else Plan invalide
        H-->>U: DomainRejection
    end
```

### UC11 · Annuler une randonnée (`cancelHike`)

#### Niveau 1

```mermaid
sequenceDiagram
    actor A as Organisateur ou administrateur
    participant U as Commande
    participant S as CurrentSession
    participant H as HikesFacade
    participant R as RegistrationsFacade
    participant P as HikersFacade
    participant N as NotificationsFacade
    A->>U: cancelHike(hikeId, motif)
    U->>S: account()
    U->>H: withHike(hikeId) si session présente
    alt Acteur autorisé et annulation valide
        U->>R: active(hikeId)
        U->>P: find(hikerId) pour chaque inscription active
        U->>H: cancel(hike, motif, acteur, now)
        U->>R: cancelAll(hikeId, acteur, now)
        U->>N: cancellation pour chaque inscription annulée
    else Demande invalide
        U-->>A: DomainRejection
    end
```

#### Niveau 2

```mermaid
sequenceDiagram
    participant U as Commande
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
    participant D as NotificationRepository
    participant F as NotificationFactory
    participant C as EmailService
    participant E as DomainEventEmitter
    U->>S: account()
    break Session absente
        Note over U: DomainRejection
    end
    U->>H: withHike(hikeId)
    H->>HD: find(hikeId)
    break Acteur non autorisé ou randonnée inconnue
        Note over U: DomainRejection
    end
    U->>R: active(hikeId)
    R->>RD: findByHike(hikeId)
    loop Par inscription active
        U->>P: find(hikerId) ou refus si absent
        P->>PD: find(hikerId)
    end
    U->>H: cancel(hike, motif, acteur, now)
    H->>O: cancel(motif, acteur, now)
    break Motif vide, randonnée annulée ou départ atteint
        H-->>U: DomainRejection
    end
    H->>HD: save(randonnée annulée et historique)
    H->>E: emit(HikeStatusChanged)
    U->>R: cancelAll(hikeId, acteur, now)
    R->>RD: findByHike(hikeId)
    loop Par inscription active
        R->>I: cancel()
        R->>RD: save(inscription annulée)
        R->>E: emit(RegistrationStatusChanged)
    end
    loop Par inscription annulée
        U->>N: cancellation avec motif
        N->>D: find(clé)
        opt Avis absent
            N->>F: create(clé, contenu)
            N->>D: save(PENDING)
            N->>E: emit(NotificationQueued)
        end
        opt Avis en attente
            N->>C: send(notification)
            opt Envoi accepté
                N->>D: save(SENT)
                N->>E: emit(NotificationSent)
            end
        end
    end
```

## 7. Déclaration d’utilisation de l’IA générative

OpenAI Codex (GPT-6) a servi à implémenter les commandes Kotlin, les définitions d’étapes Cucumber et les stubs de test à partir de la conception fournie par l’équipe. La consigne était de respecter les interfaces et les contrats existants. L’équipe a vérifié le résultat en relisant le code et en exécutant les contrats avec Gradle.

## 8. Références

- Groupe 13, conception initiale et règles fonctionnelles du CAR-HMS. [Rapport du livrable 1](rapport-livrable1.md)
- Énoncé `Livrable 2 · Domaine`, SEG 3502, automne 2026.
- Exemple d’architecture cité dans l’énoncé, branche `uc_realization`. [Auction System Tutorials](https://github.com/SEG3102Fall2026/auction-system-tutorials/tree/uc_realization)
- Documentation du moteur de contrats et de la syntaxe des diagrammes. [Cucumber JVM](https://cucumber.io/docs/installation/java/) · [Mermaid](https://mermaid.js.org/intro/)
