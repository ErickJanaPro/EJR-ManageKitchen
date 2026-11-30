---
title: "EJR-ManageKitchen"
subtitle: "Plateforme SaaS de Restauration Connectée (B2B & B2C) — Dossier de projet"
author:
  - MEKSEM Rayane
  - JANA GUANA Erick
  - KPINSO-FOLLY Joël
date: "Master 1 MIAGE — Année universitaire 2026-2027 — Version v1.0.0"
lang: fr
---

# Suivi du document

Ce dossier est versionné dans le dépôt principal (`doc/DOSSIER.md`) et compilé en PDF par l'intégration continue. Il évolue à chaque livraison de version.

| Version | Rendu | Contenu ajouté ou modifié |
|---|---|---|
| Rendu 1 | Dossier de lancement | Équipe, projet, scénarios, architecture envisagée, protocole IA, dépôt |
| **v0.1.0** | Rendu 2 | Structure du code unifiée, workflow Git, intégration continue, badges, journal des fonctionnalités livrées (section 8) |
| **v0.2.0** | Rendu 3 | E-mails réels (F7), stock (F2), parcours client (B2C), mise à jour de la CI, méthode de travail en équipe |
| **v1.0.0** | Rendu final | Fonctionnalités F1 à F10 intégrées, back-office, conteneurisation, bilan du travail en équipe, limites connues et évolutions |

# Présentation du projet et caractère innovant

La plateforme unifie deux univers traditionnellement séparés dans la restauration : la **gestion opérationnelle interne (B2B)** et l'**expérience client (B2C)**.

- **Espace Entreprise (B2B)** : gestion de la chaîne d'approvisionnement (fournisseurs, approvisionnements, fiches techniques des recettes, stock) et pilotage en cuisine grâce à un écran de cuisine (*Kitchen Display System*, KDS).
- **Espace Client (B2C)** : consultation du menu en fonction des stocks réels, commande en ligne, assistant conversationnel et suivi de livraison.

Trois innovations structurent le projet :

1. **Le temps réel** : grâce aux WebSockets, une commande client apparaît instantanément sur l'écran de cuisine, et chaque changement d'état (par exemple « Commande prête ») déclenche une notification immédiate chez le client.
2. **L'assistant IA contextuel** : un agent conversationnel guide le client en tenant compte de ses préférences (allergies, régime) et de la disponibilité réelle des plats.
3. **La géolocalisation** : localisation de l'établissement et suivi des livraisons sur une carte interactive.

# Équipe, comptes développeurs et répartition

L'équipe compte trois étudiants. Le travail est découpé selon les principes du *Domain-Driven Design* : chaque développeur est propriétaire d'un domaine métier, de la base de données jusqu'à l'API.

| Membre | Compte GitHub | Domaine | Feature majeure |
|---|---|---|---|
| MEKSEM Rayane | <https://github.com/Rayanemksm1> | Dev 1 — Supply Chain & Finances | Liaison recettes-stocks et décrémentation automatique |
| JANA GUANA Erick | <https://github.com/ErickJanaPro> | Dev 2 — Commandes & Opérations | KDS et machine à états temps réel |
| KPINSO-FOLLY Joël | <https://github.com/Joel4webb> | Dev 3 — Espace Client & IA | Assistant IA et parcours B2C |

## Périmètre fonctionnel (10 fonctionnalités)

| Domaine | Fonctionnalités |
|---|---|
| Supply Chain & Finances (Dev 1) | F1 Fournisseurs · F2 Stock · F3 Recettes et menus · F4 Finances |
| Commandes & Opérations (Dev 2) | F5 Utilisateurs et rôles · F6 Commandes et statuts · F7 Notifications |
| Espace Client & IA (Dev 3) | F8 Géolocalisation et carte · F9 Recommandations · F10 Chat et assistant IA |

# Scénario d'usage nominal

1. **Choix (Espace Client)** : le client se connecte et demande à l'assistant IA : « Je suis végétarien, que me conseilles-tu ? ». L'assistant interroge le catalogue des plats disponibles (Dev 1) et propose une sélection.
2. **Commande (API)** : le client valide son panier (`POST /api/orders`). La requête est traitée par le module Commandes (Dev 2).
3. **Décrémentation (Supply Chain)** : dans la même transaction, le module Commandes appelle le module Stock (Dev 1), qui déduit les ingrédients des plats commandés. Si le stock est insuffisant, la commande est refusée et rien n'est enregistré.
4. **Cuisine en temps réel (KDS)** : la commande apparaît instantanément sur l'écran de cuisine avec le statut *Nouvelle*. Le cuisinier la passe *En préparation*, puis *Prête*.
5. **Clôture et notification** : le passage à *Prête* notifie le client (WebSocket et e-mail). Il vient récupérer sa commande (*Récupérée*) ou elle part en livraison (*Livrée*), avec un suivi sur la carte (Dev 3).

# Architecture et frameworks

## Couches

| Couche | Choix retenus |
|---|---|
| Front-end | Pages HTML/CSS/JavaScript servies par Spring (espace client, écran cuisine, back-office) ; Leaflet.js et OpenStreetMap pour la carte |
| API | REST/JSON, documentée automatiquement avec OpenAPI/Swagger (`/swagger-ui.html`) ; WebSocket STOMP pour le temps réel |
| Back-end | Java 17+, Spring Boot 3.5, Spring Security avec jetons JWT, rôles CLIENT / CUISINIER / ADMIN |
| Base de données | PostgreSQL 16 (via Docker Compose), Spring Data JPA, migrations versionnées avec Flyway |
| Build et qualité | Gradle (Kotlin DSL) avec wrapper, tests JUnit 5 et MockMvc, couverture JaCoCo, GitHub Actions, CodeQL |
| Déploiement | Image Docker multi-étapes ; `docker compose --profile app up` lance l'application, PostgreSQL et Mailpit |

L'application est un **monolithe modulaire** : une seule application Spring Boot, découpée en domaines indépendants qui communiquent par des contrats explicites (interfaces Java, API REST, événements).

## Organisation du code

Le code est rangé par domaine, puis **par fonctionnalité** : chaque dossier contient tout ce qui concerne une fonctionnalité (entité, repository, service, contrôleur, DTO).

```
app/src/main/java/com/ejr/managekitchen/
|-- ManageKitchenApplication.java  (unique classe de démarrage)
|-- common/        sécurité JWT, gestion des erreurs, Swagger
|-- supplychain/   Dev 1 : supplier (F1), stock (F2), recipe (F3),
|                          finance (F4), shared
|-- operations/    Dev 2 : user (F5, + auth), order (F6, + kitchen),
|                          notification (F7), realtime
|-- customer/      Dev 3 : menu, map (F8), profile et recommendation
                           (F9), assistant (F10), reservation
```

## Communication entre domaines

- **Commandes -> Supply Chain** : le module Commandes définit deux interfaces, `MenuCatalogPort` (plats, prix, disponibilité) et `StockPort` (décrémentation), que le domaine Supply Chain implémente (`SupplyChainAdapter`). Une implémentation simulée reste disponible pour les tests du domaine Commandes.
- **Commandes -> Client et Notifications** : chaque création ou changement de statut publie un événement `OrderStatusChangedEvent`. Les notifications, l'écran de cuisine et le suivi de livraison (Dev 3) y réagissent sans dépendre du code des commandes.
- Les contrats détaillés sont décrits dans `doc/CONTRATS_OPERATIONS.md`.

## Machine à états d'une commande

```
NOUVELLE -> EN_PREPARATION -> PRETE -> LIVREE      (livraison)
                                   -> RECUPEREE   (retrait sur place)
```

Toute autre transition est refusée (HTTP 409). Seuls le cuisinier et l'administrateur peuvent changer un statut.

# Protocole d'usage de l'IA

## L'IA dans le produit (feature de Dev 3)

- **Technologie** : appel direct à l'API Google Gemini (clé `GEMINI_API_KEY`).
- **Pas d'hallucination de plats** : à l'ouverture du chat, le back-end récupère le menu actif (sans les plats en rupture) et l'injecte dans une instruction système masquée, avec le profil du client (allergies, régime). L'IA a pour consigne de ne proposer que des plats présents dans ce menu.
- **Repli en cas d'indisponibilité** : en cas d'erreur de l'API externe (quota, délai dépassé), l'interface bascule automatiquement sur un affichage statique « Nos suggestions du chef », construit à partir des plats les plus vendus (`OrderQueryService.bestSellers`) et des recommandations du profil client (F9). Sans clé d'API, l'application fonctionne entièrement en mode dégradé.

## L'IA dans le développement

L'équipe s'est aidée d'un assistant IA conversationnel pour rédiger le plan de projet, produire le squelette du domaine Commandes & Opérations et unifier la structure du dépôt. Tout le code proposé est relu, compris, testé (`./gradlew test`) et validé par l'équipe avant d'être fusionné par pull request. Le membre qui fusionne reste responsable du code intégré.

# Dépôt, organisation et qualité

## Dépôt

- **URL** : <https://github.com/ErickJanaPro/EJR-ManageKitchen>
- **Documentation** : dossier `/doc` (ce document, contrats entre domaines), `README.md` (installation), `CONTRIBUTING.md` (règles d'équipe).

## Workflow Git

- `main` reçoit uniquement les versions rendues, chacune figée par un tag (`v0.1.0`, `v0.2.0`, puis `v1.0.0` pour ce rendu) et publiée comme *Release* GitHub avec le PDF du dossier.
- `develop` est la branche d'intégration et la branche par défaut du dépôt.
- Une branche par fonctionnalité, `feature/F<n>-<sujet>`, fusionnée dans `develop` par pull request.
- `main` et `develop` sont **protégées** : pas de push direct, et chaque pull request doit être approuvée par un autre membre.

## Intégration continue

À chaque push sur `main` / `develop` et à chaque pull request, GitHub Actions :

1. compile le projet et lance tous les tests ;
2. mesure la couverture de code avec JaCoCo, publie les rapports et met à jour le badge de couverture ;
3. construit l'image Docker de l'application ;
4. analyse la qualité et la sécurité du code avec CodeQL (Java et JavaScript).

Une pull request ne peut pas être fusionnée si la compilation, les tests ou la construction de l'image échouent. Le dossier PDF est compilé par un workflow séparé, déclenché uniquement quand le dossier `doc/` change.

## README et badges

Le `README.md` affiche les badges de **build (CI)**, de **version** (dernier tag), de **licence** (MIT), de **couverture de tests** (JaCoCo) et de **qualité du code** (CodeQL), ainsi que les instructions d'installation : prérequis, variables d'environnement, base de données via Docker Compose et lancement avec Gradle.

# Journal des versions

## v1.0.0 (Rendu final)

Cette version intègre les dix fonctionnalités du périmètre dans une seule application. Le scénario nominal (section 3) fonctionne de bout en bout avec les vraies implémentations de chaque domaine : il n'y a plus de simulateur entre les domaines.

### Socle commun, déploiement et intégration continue

- **Conteneurisation** : `Dockerfile` multi-étapes (compilation avec le JDK 17, exécution avec un JRE 17 sous un utilisateur non privilégié). Le service `app` de Docker Compose démarre après la base de données (contrôle de santé PostgreSQL) et envoie ses e-mails vers Mailpit. `docker compose --profile app up -d --build` lance toute la plateforme sans installer Java.
- **Sécurité** : le secret JWT de développement est refusé au démarrage hors des profils `dev` et `test`, ce qui oblige à fournir un vrai secret en production. Les alertes CodeQL ont été corrigées (paramètres inutilisés, injection dans les journaux : les URL sont nettoyées avant d'être journalisées).
- **CI** : l'image Docker est construite à chaque pull request ; le dossier PDF est compilé dans un workflow séparé, limité aux changements de `doc/`, avec un délai maximal.

### Fonctionnalités livrées par membre

**Erick — Commandes & Opérations (F5, F6, F7)**

- **F5** : écran « Utilisateurs » ajouté au back-office (liste des comptes, création d'un cuisinier, d'un administrateur ou d'un client qui ne peut pas s'inscrire seul, modification du rôle, désactivation et réactivation) ; un administrateur ne peut pas désactiver son propre compte.
- **F6** : commande validée contre le **vrai stock** de la supply chain. Un test d'intégration vérifie la décrémentation exacte des ingrédients et l'annulation complète (rien n'est enregistré, stock inchangé) quand un seul ingrédient manque.
- **F6 — écran de cuisine (KDS)** : rechargement automatique des commandes à chaque reconnexion du WebSocket (aucune commande perdue après une coupure réseau), messages d'erreur intégrés à l'écran, retour à la connexion quand la session expire.
- **F7** : tests de la notification de la cuisine (chaque cuisinier actif est prévenu d'une nouvelle commande, un compte désactivé ne l'est pas) et de l'isolation des notifications entre utilisateurs.
- Tests ajoutés : gestion des comptes par l'administrateur (création, doublon, désactivation, accès refusé au cuisinier), secret JWT, commande avec stock réel.

**Rayane — Supply Chain & Finances (F1 à F4)**

- **F3** : fiches techniques des plats (ingrédients et quantités), coût matière calculé, allergènes et régimes alimentaires, disponibilité d'un plat déduite du stock réel. `SupplyChainAdapter` implémente les contrats du domaine Commandes : la **décrémentation automatique** du stock au moment de la commande (feature majeure) est en place.
- **F4** : tableau de bord financier sur une période (chiffre d'affaires, achats, matière consommée, pertes, marge) et rentabilité par plat. Le chiffre d'affaires est lu dans le domaine Commandes (`OrderQueryService.revenueBetween`).
- **Back-office** (`/admin/index.html`, réservé aux administrateurs) : tableau de bord, suivi des commandes, stock et journal des mouvements, plats et recettes, fournisseurs et ingrédients.
- Tests : recettes, finances, page d'administration.

**Joël — Espace Client & IA (F8 à F10)**

- **F8** : géolocalisation et carte Leaflet ; le suivi d'une livraison démarre automatiquement quand la commande passe à « Prête » (abonnement à l'événement `OrderStatusChangedEvent`, sans dépendre du code du domaine Commandes).
- **F9** : profil alimentaire du client (allergies, régime) et recommandations personnalisées, filtrées sur les plats réellement disponibles.
- **F10 (feature majeure)** : assistant culinaire basé sur Google Gemini, qui reçoit le menu disponible et le profil du client ; mode dégradé automatique (« Nos suggestions du chef », à partir des recommandations et des meilleures ventes) si l'API ne répond pas.
- **Réservation de table** : plan de salle en 2D (11 tables, 40 places), disponibilités, réservation par le client et suivi par le personnel.
- Refonte de l'Espace Client en plusieurs pages (commande, suivi, profil, réservation).
- Tests : carte et livraisons, profil, recommandations, assistant, réservations.

### Bilan du travail en équipe

- Chaque évolution a suivi le même chemin : **issue** (avec une liste de tâches), **branche** dédiée créée depuis le dernier `develop`, **pull request** relue et approuvée par un autre membre, fusion seulement quand la compilation, les tests et la construction de l'image Docker passent. Les branches sont supprimées automatiquement après la fusion.
- **Intégrer le travail des autres sans le dénaturer** : quand un membre a eu besoin d'intervenir dans le domaine d'un autre (par exemple l'écran « Utilisateurs » ajouté au back-office de Rayane), il a réutilisé les composants existants sans modifier ceux de l'autre membre, et la pull request a été relue par le propriétaire du domaine. Un défaut repéré dans le code d'un autre membre lui est signalé en revue plutôt que corrigé à sa place.
- Les contrats entre domaines (`doc/CONTRATS_OPERATIONS.md`, `doc/CONTRATS_SUPPLYCHAIN.md`) ont permis à chacun d'avancer en parallèle : les hypothèses de départ (statut `RECUPEREE` pour le retrait, clôture de la commande par la cuisine, chiffre d'affaires compté à la remise au client) ont été confirmées par l'intégration des trois domaines.
- Avant chaque pull request, la branche est remise sur le dernier `develop` (`git fetch` puis `git rebase`) ; `git push --force-with-lease` n'est utilisé que sur sa propre branche.

## v0.2.0 (Rendu 3)

### Socle commun et intégration continue

- Actions GitHub mises à jour pour Node.js 24 (CodeQL v4, checkout v5…), et correction de l'envoi des résultats CodeQL (permission `actions: read` manquante), qui échouait sur toutes les pull requests.
- Suppression automatique des branches après leur fusion.
- Conteneurisation : préparée pendant ce rendu, livrée en v1.0.0.

### Fonctionnalités livrées par membre

**Erick — F7 : envoi réel des e-mails de notification (issue #13)**

- Quand une commande passe à « Prête », le client reçoit un e-mail (SMTP avec `spring-boot-starter-mail`) en plus de la notification WebSocket, avec un texte adapté au retrait ou à la livraison.
- Envoi en arrière-plan (`@Async`) : le cuisinier n'attend pas ; un échec d'envoi est journalisé et ne bloque jamais la commande.
- Adresses e-mail masquées dans les journaux (donnée personnelle).
- Deux modes : `log` par défaut (tests, postes sans configuration) et `smtp` ; Mailpit dans Docker Compose pour lire les e-mails en développement (`http://localhost:8025`).
- Tests : construction du message, échec d'envoi, masquage des adresses, et scénario complet (e-mail envoyé au bon client au passage à « Prête »).

**Rayane — F2 : gestion du stock**

- Stock par ingrédient avec seuil d'alerte, et historique de chaque mouvement (entrée, ajustement, sortie) ; nouvelles tables créées par une migration Flyway datée.
- API `/api/stock` : consultation du stock, des ingrédients sous le seuil (`/low`) et de l'historique des mouvements ; réception de marchandise (`/receive`), ajustement après inventaire (`/adjust`) et réglage du seuil (`/threshold`).
- Droits : l'administrateur gère le stock, le cuisinier peut le consulter, le client n'y a pas accès.
- Consommation d'ingrédients qui refuse un stock insuffisant (erreur 409), première brique de la décrémentation automatique au moment des commandes.
- Tests : stock initial à zéro, réception et traçabilité, quantités invalides, ajustement, liste des stocks bas, ingrédient inconnu (404), consommation avec stock insuffisant, et contrôle des droits par rôle.

**Joël — Parcours client B2C**

- Connexion et inscription du client depuis l'Espace Client, avec le jeton JWT du socle commun.
- Menu dynamique aligné sur le catalogue de plats (prix, description, disponibilité), et panier avec choix entre retrait et livraison ; validation de la commande via l'API Commandes.
- Suivi en direct : statut des commandes et notifications reçus en temps réel par WebSocket, historique des commandes et des notifications, notifications marquées comme lues.
- Refonte de l'interface (navigation, panier, section de suivi).
- Tests : menu accessible sans connexion et cohérent avec le catalogue, page d'accueil publique.

### Méthode de travail en équipe

- Une issue GitHub par fonctionnalité, une branche par issue (`feature/F<n>-…`), une pull request vers `develop` relue et approuvée par un autre membre ; l'issue se ferme automatiquement à la fusion (`Closes #n`).
- Commits courts et thématiques (`build`, `feat`, `test`, `docs`, `ci`).
- Avant d'ouvrir une pull request, chaque branche est remise sur le dernier `develop` (`git fetch` puis `git rebase`), pour intégrer le travail des autres sans commit de fusion inutile.
- Un correctif qui concerne toute l'équipe (par exemple la CI) passe par sa propre branche et sa propre pull request, puis il est intégré dans les branches en cours.

## v0.1.0 (Rendu 2)

### Socle commun

- Structure unique : un seul projet Gradle, package `com.ejr.managekitchen`, un dossier par fonctionnalité.
- Sécurité : authentification par jeton JWT, rôles CLIENT / CUISINIER / ADMIN, réponses d'erreur homogènes.
- Base PostgreSQL lancée avec Docker Compose ; schéma versionné par Flyway.
- Intégration continue, badges et documentation (voir section précédente).

### Fonctionnalités livrées par membre

**Erick — Commandes & Opérations (feature majeure : KDS et machine à états temps réel) — livrée**

- F5 : inscription, connexion par JWT, gestion des comptes par l'administrateur, comptes de démonstration.
- F6 : passage de commande avec vérification des plats et décrémentation du stock dans la même transaction ; machine à états avec historique des statuts ; écran de cuisine (`/kds/`) mis à jour en temps réel par WebSocket.
- F7 : notification de la cuisine à chaque nouvelle commande, et du client quand sa commande est prête (WebSocket, plus e-mail simulé dans les journaux en attendant le choix d'un service d'envoi).
- Tests : machine à états (tests unitaires) ; scénario complet de commande, contrôle d'accès par rôle et isolation des commandes entre clients (tests d'intégration).

**Rayane — Supply Chain & Finances**

- F1 : gestion des fournisseurs (création, consultation, modification, suppression) et des ingrédients rattachés, avec contrôle des doublons ; tests d'intégration.
- Feature majeure (liaison recettes-stocks et décrémentation automatique) : livrée en v1.0.0.

**Joël — Espace Client & IA**

- Squelette de l'Espace Client : page d'accueil (`index.html`, `style.css`, `app.js`) qui charge et affiche le menu dynamiquement, avec Leaflet.js déjà intégré pour la future carte (F8).
- API B2C de consultation du menu : `GET /api/customer/menu`, alimentée par un service de données de démonstration en attendant le catalogue réel du domaine Supply Chain.
- Guide de contribution de l'équipe (`CONTRIBUTING.md`) : Gradle comme outil de build unique, architecture DDD, workflow Git.
- Feature majeure (assistant IA et parcours B2C) : la v0.1.0 en pose la première brique, la consultation du menu ; l'assistant IA reste à livrer.

### Changements par rapport au dossier de lancement

- Package `com.restaurant` remplacé par `com.ejr.managekitchen`, conformément au guide de contribution de l'équipe ; organisation par fonctionnalité dans chaque domaine.
- Outil de build unique : Gradle (Maven abandonné).
- Ajout du statut `RECUPEREE` pour le retrait sur place, à côté de `LIVREE`.
- La décrémentation du stock a lieu dès la validation de la commande, dans la même transaction.


# Limites connues et évolutions

| Sujet | Limite actuelle | Évolution proposée |
|---|---|---|
| Livraison | Aucun rôle de livreur : le cuisinier ou l'administrateur passe la commande à « Livrée » au moment où il la remet au livreur, ce qui termine aussi le suivi sur la carte. | Ajouter un rôle `LIVREUR` qui confirme lui-même la livraison ; « Livrée » serait alors posé à l'arrivée chez le client. |
| Administration | Tous les administrateurs ont les mêmes droits : un administrateur peut modifier ou désactiver le compte d'un autre. | Ajouter un rôle `SUPER_ADMIN` (le gérant), seul autorisé à attribuer ou retirer le rôle ADMIN, et dont le compte ne peut pas être désactivé. |
| Comptes clients | L'administrateur peut créer un compte client, par exemple pour une personne âgée qui ne s'inscrit pas seule ; le client doit ensuite changer le mot de passe provisoire, mais aucune route ni aucun écran ne le permet encore. | Ajouter `PUT /api/users/me/password` et le formulaire correspondant dans le profil. |
| Back-office | L'adresse `/admin/` renvoie une erreur 404 : seule `/admin/index.html` fonctionne. | Ajouter une redirection, comme pour l'écran de cuisine (`/kds/`). |
| Fournisseurs | L'API `/api/suppliers` est accessible à tout utilisateur connecté, alors qu'elle ne sert qu'au back-office. | Restreindre ces routes au rôle ADMIN, comme le stock et les plats. |
| Finances | La matière est comptée à la commande et le chiffre d'affaires à la remise au client : sur une courte période, la marge peut être légèrement sous-estimée. | Assumé : l'écart disparaît dès que les commandes en cours sont remises. |
