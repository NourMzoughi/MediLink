# Séance 8 — rapport final Keycloak

## Objectifs et architecture

À partir de 7f74e83, l'intégration introduit un fournisseur d'identité OIDC commun aux six étudiants. Avant, Gateway et services utilisaient des identifiants métier transmis par les clients. Après, les accès Event et les endpoints d'identité vérifient le JWT, puis résolvent le profil actif associé à sub.

```mermaid
flowchart LR
  subgraph Avant
    A[Angular] --> G[Gateway]
    G --> E[Event]
    E --> U[User]
  end
  subgraph Après
    B[Angular] --> K[Keycloak 26.8.4]
    B -->|JWT| H[Gateway sécurisée]
    H --> I[Event sécurisé]
    I -->|Feign JWT| V[User : profil sub]
    I -->|Outbox| R[RabbitMQ]
    R --> W[Blood et Forum]
  end
```

Java 17, Spring Boot/Cloud, Maven, PostgreSQL, MySQL, RabbitMQ, Angular 17.3, keycloak-js 26.2.5, Playwright 1.66.1. Voir [guide équipe](KEYCLOAK_TEAM_GUIDE.md), [rapport sécurité](KEYCLOAK_SECURITY_REPORT.md) et [rapport Angular](KEYCLOAK_ANGULAR_TEST_REPORT.md).

## Revue de sécurité réelle

Le 26/12/2026, Discovery et les propriétés des trois clients actifs ont été lus via l'API d'administration sans afficher les jetons. medilink-angular et medilink-postman sont publics, code activé avec PKCE S256, flux implicite/direct, comptes de service désactivés. Angular : redirect http://localhost:4200/*, origine exacte http://localhost:4200, logout http://localhost:4200/signed-out. Postman : deux callbacks officiels et aucune origine Web. medilink-api : bearer-only. Les mappers des deux clients publics ajoutent l'audience. Les quatre comptes et leurs rôles ont été contrôlés et conservés.

Gateway valide signature, issuer, expiration et audience, mappe les rôles, interdit les routes non prévues, gère CORS localhost:4200 et 401/403. Event vérifie également les JWT sur ses entrées directes et la propriété via le profil User. User protège /api/users/me et /internal/users/**, sans migration historique. Feign propage le JWT du contexte de requête. RabbitMQ transporte les enveloppes métier via outbox, sans identité technique JWT. L'interceptor Angular limite l'envoi au serveur Gateway /api/**, le guard contrôle le profil réel, les jetons restent dans l'adaptateur en mémoire, refresh partagé, retry 401 unique et logout Keycloak. Les tests couvrent entre autres 403 sans logout et les renouvellements concurrents.

| Action | ADMIN | PATIENT | VOLUNTEER | DOCTOR |
|---|---|---|---|---|
| Événements publiés | Oui | Oui | Oui | Oui |
| Créer, publier, gérer événements et missions | Oui | Non | Non | Non |
| Inscription | Gestion | Propre | Propre | Non |
| Candidature | Gestion | Non | Propre | Non |
| Blood, Forum, RDV (Gateway actuelle) | Oui | Non | Non | Non |

Les anciens endpoints directs User, Blood, Forum et RDV nécessitent une sécurisation propre par leurs responsables. Les modules doivent définir règles métier, propriété, propagation Feign et accès techniques explicites. Config Server/Eureka, RabbitMQ et bases nécessitent un durcissement réseau et TLS en production. Le mode local start-dev utilise HTTP. L'administration permanente est documentée dans le guide ; aucun compte administrateur existant n'a été remplacé.

## Corrections finales

Les boutons se fondent sur les inscriptions/candidatures du profil réel. PENDING et CONFIRMED/ACCEPTED bloquent les doubles soumissions. REJECTED reste bloqué jusqu'à annulation, seule CANCELLED permet la nouvelle demande. Les requêtes sont bloquées pendant leur exécution et la synchronisation ; sur HTTP 409 la liste est actualisée et le message métier affiché. Les verrous transactionnels et les contraintes uniques existants restent en place. Les capacités sont appliquées par confirmation/acceptation. Un nouveau test concurrent envoie deux demandes identiques de chaque type et vérifie 201/409 et une seule ligne. Les tests de capacité historiques sont maintenus.

Libellés des huit statuts et six types, badges lisibles, dates locales françaises, confirmations avant annulations/suppressions, distinction chargement/erreur/vide. La section BUS PARTAGÉ disparaît pour les rôles non ADMIN. Blood présente les campagnes opérationnelles et l'intégration restante. Forum utilise les champs réels categoryName, createdAt et commentCount.

## Builds et tests réellement exécutés le 26/12

Les builds Maven sont effectués sur une copie temporaire des sources afin de conserver les processus de démonstration et leurs bases actives.

| Module Maven | Tests | Résultat |
|---|---:|---|
| Eureka | 1 | Réussi |
| Config | 1 | Réussi |
| Gateway | 6 | Réussi |
| User | 1 | Réussi |
| Event & Volunteer | 16 | Réussi |
| Blood Donation | 14 | Réussi |
| Forum | 34 | Réussi |
| Total | 73 | 7/7 builds, 0 échec, 0 erreur, 0 ignoré |

Rapports XML Surefire contrôlés. +1 test Java par rapport aux 72 de 8.8. Angular npm ci sur copie temporaire, build production et 9 tests réussis (+3 pour les libellés) avec un avertissement de budget CSS sidebar préexistant. RDV npm ci et compilation TypeScript réussis ; le package ne définit aucun script de test. Playwright exécuté sur l'environnement isolé actif : code de sortie 0 après correction des sélecteurs liés aux nouveaux libellés et de la lecture du corps de réponse avant F5. Les quatre comptes ont été authentifiés en Authorization Code + PKCE contre le vrai Keycloak.

| Parcours réel 8.11 | Résultat |
|---|---|
| ADMIN création, modification, publication et mission | Réussi |
| Réception de la campagne Blood et de la discussion Forum | Réussi |
| PATIENT inscription, 409 doublon direct, état désactivé après F5, annulation, réinscription, /forbidden | Réussi |
| VOLUNTEER candidature, 409 doublon direct, F5, annulation, nouvelle candidature, lecture étrangère 403 | Réussi |
| ADMIN confirmation, acceptation, refus ; participants voient les nouveaux statuts | Réussi |
| DOCTOR lecture seule, F5 | Réussi |
| Date française, statuts, sidebar ADMIN/non ADMIN, largeur mobile 390/tablette 768/bureau 1280 | Réussi (contrôles automatisés ciblés) |
| Renouvellement JWT, révocation de la session de test, expiration, logout et retour navigateur | Réussi |
| Destination JWT, erreurs JS et CORS au cours des scénarios | Réussi : 4 erreurs HTTP attendues, aucune autre erreur console ni erreur JS |
| Postman GUI 8.11 | Non exécuté ; validations manuelles 8.10 rapportées ci-dessous |

Les tests de régression utilisent le navigateur et les véritables services. Les suites Maven couvrent aussi les signatures et claims JWT invalides, propriétaires, limites de capacité et RabbitMQ. Les dates sont formatées à partir des LocalDateTime reçus, sans imposer un fuseau. Le rendu responsive a été vérifié par les assertions de largeur et de visibilité, sans revue graphique exhaustive.

## Audit npm réel

Audit complet et production (npm audit --omit=dev) et npm outdated exécutés. Corrections compatibles sans --force, sans migration majeure et sans suppression de lockfile.

| Projet / portée | Avant faible/modérée/haute/critique | Après faible/modérée/haute/critique | Total avant → après |
|---|---|---|---|
| Angular complet | 4/34/25/4 | 4/34/25/4 | 67 → 67 |
| Angular production | 0/4/4/0 | 0/4/4/0 | 8 → 8 |
| RDV complet | 1/6/0/2 | 0/5/0/2 | 9 → 7 |
| RDV production | 0/6/0/2 | 0/5/0/2 | 8 → 7 |

Angular compte 11 dépendances directes signalées et 56 transitives, dont 8 directes en production. Les critiques piscina, tar, vite et websocket-driver sont dans l'outillage de développement. Les corrections proposées requièrent une migration majeure Angular ; Angular 17 est hors support, programmer une mise à niveau progressive et revalidation des versions Node/TS. RDV compte désormais 2 directes (eureka-js-client, sequelize) et 5 transitives signalées, toutes dans l'arbre production. Axios 1.21.1 → 1.23.0 et minimatch/brace-expansion/@isaacs/nonrecursive-glob-match ont été mis à jour dans leurs contraintes existantes. Les deux critiques request et form-data restent sans correctif npm compatible dans l'arbre Eureka. Prévoir remplacement ou mise à jour du client Eureka, ainsi qu'une revue Sequelize ; npm propose une rétrogradation majeure non retenue. Les rapports JSON détaillés sont conservés localement dans %TEMP%/medilink-811-audit, hors Git.

## Tests rapportés par l'étudiant

Postman : PATIENT authentifié, 401 sans JWT, lecture 200, création 403, ADMIN 201, DRAFT interdit, publication 200, campagnes Blood et discussions Forum 200, inscription 201, lecture étrangère 403. Angular : parcours quatre rôles, création/modification/publication, mission, inscriptions, candidatures, F5, logout et /forbidden. Ce sont les résultats manuels rapportés pour 8.10. La collection Postman graphique n'a pas été rejouée durant 8.11.

## Données et environnement

Les dix conteneurs existants restent actifs, y compris les deux Keycloak sains, quatre ressources fictives et quatre historiques. Les tests navigateur utilisent des événements fictifs à titre unique. Requêtes de lecture PostgreSQL : événement 7, sa mission, son inscription et sa candidature toujours présents. Requête de lecture historique MySQL : 13 profils. Aucun volume supprimé, aucune réinitialisation et aucune modification de JobBoard. Le serveur Angular reste actif sur localhost:4200.

## Git et partage

Branche integration/medilink-with-keycloak, base 7f74e83. Aucun push autorisé. Les secrets Keycloak réels sont dans docker/keycloak/.env ignoré. Recherche des valeurs locales exactes, motifs JWT et clés privées dans les fichiers candidats et dans l'historique de base : aucune correspondance. Les configurations historiques comportent des exemples et valeurs de développement ; les responsables doivent vérifier toute réutilisation de ces identifiants hors démonstration. L'administration permanente et la rotation des mots de passe locaux sont à organiser sur chaque poste. Les modifications sont réparties par responsabilité dans les commits locaux de cette branche.

## Séance 9

Le groupe dispose d'une base commune de développement. Mettre en place les protections restantes des quatre domaines, le rapprochement vérifié des profils historiques et la mise à niveau des dépendances. Le Docker Compose global relève de la prochaine séance. Voir le [guide équipe](KEYCLOAK_TEAM_GUIDE.md) pour les commandes de lancement et d'arrêt.
