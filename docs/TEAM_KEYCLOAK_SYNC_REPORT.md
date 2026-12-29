# Synchronisation 8.12A — User et Forum

## Git au 26 décembre 2026

Le worktree MediLink-Keycloak était propre à 3d079e0 (+14 / −1 face à origin/integration/medilink-with-forum). Sauvegarde locale backup/medilink-keycloak-validated-2026-12-26 sur ce même commit. Nouveau worktree MediLink-Team-Sync, branche integration/medilink-team-keycloak-sync. Fetch origin effectué. Intégration sélective par application à trois voies, avec références sources et attribution dans les commits. L'historique des contributeurs reste disponible dans les branches sources.

```mermaid
flowchart LR
  D[d8e3e27] --> P[212f238]
  P --> N[a83d23f Nour]
  P --> K[3d079e0 Keycloak]
  D --> F[Forum Aymen] --> A[b517e7f]
  K --> T[Team Sync]
  N -. User .-> T
  A -. Forum .-> T
```

| Branche origin | Tête et auteur | Base avec 3d079e0 | Différence observée et décision |
|---|---|---|---|
| integration/medilink-with-forum | a83d23f NourMzoughi | 212f238 | 1 nouveau commit, 41 fichiers. Sélection User, Dockerfile, événements, tests et interface. |
| feature/forum-integration-aymen | b517e7f Aymen Boudhrioua | d8e3e27 | 12 commits non-merge dont 9decc9c équivalent. Sélection détaillée ci-dessous. |
| feature/user-service | 6bace26 NourMzoughi | 6bace26 | Ancêtre déjà présent. |
| feature/blood-donation-service | c8521df pocahontas456 | 0de1d57 | OpenFeign déjà porté par 00eb64e, même patch-id stable 138e2cece7aa1fb8c754cef356fcce91c8231b93. |
| integration/medilink-with-rdv | 9f3102a dhia0cb | d8e3e27 | Ancienne interface Events (4 fichiers), déjà évoluée localement, modèle identique. |
| feature/medical-document-service | daa86e6 FCODE19503 | daa86e6 | Structure initiale déjà présente. |
| medical-document-service | cc9bc6d alaa-bou | daa86e6 | Dossier médical indépendant, 122 fichiers, hors périmètre. |
| RDV-service | 08301a9 dhia0cb | 08301a9 | Ancêtre déjà présent. |
| main | ec64465 NourMzoughi | ec64465 | Ancêtre déjà présent. |

Comparaison des arbres et des patchs par merge-base, cherry, log --left-right --cherry-mark et diff. Les commits d4c4999 (merge historique), f9604da (intégration de base) et 2c3b05b (port configurable) recouvrent les travaux déjà intégrés, notamment 86dad3d et 9d46de6. 9decc9c est équivalent à d5b612f. Les adaptations Feign, la déduplication Event et les tests locaux sont conservés.

| Sources Aymen | Portage |
|---|---|
| c7fd1bb | Configuration centrale Forum seule, conservation de la source native config-server/src/main/resources/config. |
| e94003d | Sécurité directe, contrôles de propriété et tests Forum/Gateway adaptés à la politique commune. |
| af69cf2 | Boîte de notifications et déduplication. |
| 6948144 | Brouillon IA et tests locaux. |
| a7d04a4 | Création réservée aux auteurs et réponses authentifiées. |
| 019a074 | Ollama facultatif. |
| fc74cee | API compatible OpenAI, dont Groq. |
| 6ef9bd5 et b517e7f | Réglages Gemini et rédaction depuis le titre. |

Le conflit textuel forum-service/src/main/resources/application.yml a été résolu en conservant le nom du service et l'import Config Server. Les autres divergences ont été traitées par sélection des fichiers et adaptation des contrats. Les deux imports de realm entrants proposaient medilink-client ou medilink-frontend avec accès par mot de passe. Ils sont écartés, ainsi que les déploiements concurrents, les scripts historiques d'accès anonyme et la barre de connexion JWT User. Le Dockerfile User est repris avec tests activés. Les tests de routage Forum entrants sont regroupés dans GatewayForumSecurityTest avec authentification. La branche Forum ne fournit aucun écran Angular nouveau. L'écran existant utilise désormais les API réelles.

## Identité et autorisations

Realm actif vérifié par lecture administrative. Issuer http://localhost:8180/realms/medilink, audience medilink-api, signature via JWK, expiration et issuer obligatoires. medilink-angular et medilink-postman publics en code + PKCE S256. Origine Angular http://localhost:4200, retour /* et logout /signed-out sur cette origine. Postman accepte les deux callbacks /v1/callback et /v1/browser-callback sur oauth.pstmn.io. medilink-api reste bearer-only. Aucun changement de compte ni de rôle dans le realm.

MODERATOR est une permission Forum facultative, absente du realm actif. Pour un futur essai isolé, créer le rôle de realm MODERATOR s'il manque, puis, après autorisation, l'ajouter à un compte fictif disposant déjà d'un seul rôle métier et d'un profil actif. Conserver UserRole et les quatre rôles métier. Retirer uniquement cette attribution pour revenir en arrière. Le guard continue de vérifier le profil et Angular lit cette permission séparément.

| Méthode et chemin | Accès et contrôle |
|---|---|
| GET /api/users/me et /internal/users/me | Quatre rôles, liaison par sub. La route interne reste hors Gateway. |
| GET /api/users/{id} | ADMIN ou propriétaire actif. |
| GET /api/users et /api/users/email/{email}, POST /api/users, PUT et DELETE /api/users/{id} | ADMIN. Le rôle, le statut et la liaison ne sont pas modifiables en libre-service. |
| GET /api/doctors/** | Quatre rôles métier. |
| GET /api/patients et /api/patients/{id} | ADMIN ou DOCTOR. |
| GET /api/patients/user/{id}, /api/volunteers/user/{id} | ADMIN ou propriétaire actif. |
| Autres lectures bénévoles, écritures patients, médecins, bénévoles | ADMIN. Les autorisations trop larges des contrôleurs entrants ont été resserrées. |
| GET /internal/users/{id} | JWT Event, propriétaire actif ou ADMIN actif. |
| GET /internal/directory/{id} | Hors Gateway, clé technique générée par le lanceur pour Blood et RDV. |
| GET /api/forum/posts, /posts/{id}, /posts/{id}/comments, /categories/**, /settings | Quatre rôles métier. |
| POST /api/forum/posts et /api/forum/ai/draft, GET /api/forum/ai/status | DOCTOR, ADMIN ou MODERATOR. Publication associée au profil du JWT. |
| POST /api/forum/posts/{id}/comments et /reports | Quatre rôles, contrôle auteur par Feign. |
| PUT/DELETE discussions et commentaires, PATCH fermeture | Profil authentifié, X-User-Id vérifié et règles de propriété du service. |
| GET /api/forum/notifications?userId= | Propriétaire, filtrage public/personnel/équipe. |
| Écritures catégories et /api/forum/moderation/** | ADMIN ou MODERATOR. |
| Event, inscriptions et candidatures | Matrice de la [séance 8](SESSION_8_FINAL_REPORT.md) conservée. |

Swagger et santé des services restent accessibles selon leurs règles locales. Les anciens endpoints de gestion restent soumis à leurs permissions serveur. La validation d'activité est effectuée sur les chemins de propriété, dans Angular et dans Event. Une révocation immédiate de tous les JWT d'un profil désactivé reste à étudier.

## Messages et appels

- User publie après commit sur le topic durable medilink.events. Clés medilink.user.profile.created.v1, medilink.user.profile.updated.v1, medilink.user.status.changed.v1 et medilink.user.profile.deleted.v1. File medilink.notification.user.v1 et suffixe .dlq. JSON versionné avec UUID, type, date, source, userId, rôle et statuts. La publication User journalise un échec sans outbox durable.
- Event conserve son outbox et ses reprises. medilink.event-volunteer.health-event.published.v1 alimente les consommateurs Blood et Forum. La revendication de l'UUID évite une deuxième discussion. Les deux files métier ont leur DLQ.
- Forum publie ses événements medilink.forum.#. La file medilink.forum.notifications-inbox.v1 reçoit les événements Forum et HealthEventPublished. Déduplication par eventId, visibilité ALL, USER et STAFF. La file medilink.notification.forum.v1 reste distincte. La boîte Forum ne consomme pas les événements User.
- Event transmet le JWT à User via Feign. Forum utilise /api/users/me et la lecture par id avec l'interceptor limité au client User. Les messages AMQP et appels IA ne portent aucun JWT. Blood et RDV utilisent un répertoire technique commun limité à la lecture. La clé est aléatoire par lancement. Pour la production, préférer des comptes de service distincts avec champs minimaux, TLS et politiques propres à Blood/RDV.

## Assistant et lancement

Voir [variables du Forum](../forum-service/.env.example). Exporter dans le processus du service uniquement les variables du moteur choisi. Priorité Claude, API compatible OpenAI (Gemini par défaut, Groq configurable), Ollama local. Sans moteur, le Forum fonctionne et le brouillon indique son indisponibilité. Délais bornés, erreurs fournisseur masquées. Aucun téléchargement de modèle. Les tests IA utilisent des serveurs HTTP locaux factices et des données fictives.

Suivre le [guide équipe](KEYCLOAK_TEAM_GUIDE.md) pour installer, compiler et démarrer Keycloak. Depuis la racine, sur ports libres, exécuter `python -u docs/run-keycloak-security.py --angular-demo --background`, puis ouvrir http://localhost:4200/events. Le lanceur initialise quatre profils fictifs dans de nouvelles bases. Les anciens scripts autonomes des étapes précédentes ne sont plus le point d'entrée.

En présence d'une autre démo, choisir ce mode de validation dans deux terminaux successifs.

```powershell
python -u docs/run-keycloak-security.py --angular-demo --parallel --background
# Après READY, dans le second terminal
node frontend/tests/keycloak-browser.cjs --parallel
```

Le décalage +10000 s'applique aux services et conteneurs de test sauf Keycloak. Chromium redirige localement les connexions 4200 et 9000 vers 14200 et 19000. Les origines OIDC et CORS sont conservées. L'ouverture directe du port 14200 dans un navigateur ordinaire ne reproduit pas cette configuration. Le mode parallèle neutralise les variables des moteurs IA. Pour arrêter uniquement cette exécution, utiliser `New-Item -ItemType File -Path '<chemin stop imprimé après READY>' -Force`. Les volumes restent en place.

## Résultats contrôlés

| Module | 8.11 | 8.12A |
|---|---:|---:|
| Eureka | 1 | 1 |
| Config Server | 1 | 1 |
| API Gateway | 6 | 15 |
| User | 1 | 16 |
| Event et Volunteer | 16 | 16 |
| Blood | 14 | 14 |
| Forum | 34 | 56 |
| Total Java | 73 | 119 |
| Angular | 9 | 9 |

Sept cycles Maven clean package réussis. Surefire indique zéro erreur, échec ou test ignoré. Les 46 tests supplémentaires couvrent User (+15), Forum (+22) et Gateway (+9). Deux attentes contradictoires sur le message INACTIVE ont été réconciliées avec le contrat français et le code 400. Les tests CORS Gateway utilisent désormais le port HTTP réel du serveur de test. Le contrôle MODERATOR utilise une identité simulée sans ADMIN en environnement de test. Aucun compte réel de modération n'a été créé.

Les deux npm ci, le build Angular production et la compilation RDV ont réussi. RDV ne définit aucun script de tests. Angular conserve son avertissement de budget CSS de sidebar (3,01 ko pour 2 ko). Audit npm relancé, mêmes résultats que 8.11. Angular 67 alertes (4 faibles, 34 modérées, 25 hautes, 4 critiques), dont 8 en production (4 modérées et 4 hautes). RDV 7 en production comme au total (5 modérées, 2 critiques). Prévoir la migration Angular et la révision de la chaîne Eureka/request/form-data.

La seconde pile a exécuté les quatre connexions PKCE sur Keycloak réel, la résolution des profils à travers la Gateway, les appels Event → User et Forum → User, les accès directs 401/403, les lectures propriétaire et refus tiers, les statuts inactif et suspendu, les vérifications Config Server via /api/forum/settings et les publications Event → Blood et Forum. La file User contient 10 messages après quatre créations et trois changements de statut produisant chacun une mise à jour et un changement de statut. Les trois DLQ observées sont vides. La notification de réponse privée a été enregistrée. L'endpoint technique a refusé un appel sans clé et accepté celui du lanceur.

Playwright Chromium terminé avec code 0. ADMIN consulte les utilisateurs et son profil, publie, crée la mission, confirme, accepte et refuse. DOCTOR publie sur le Forum et conserve Event en lecture seule. PATIENT répond, ouvre ses notifications, rencontre les refus administratifs et se réinscrit après annulation. VOLUNTEER postule, annule et soumet de nouveau. Doublons 409, F5, retour navigateur, renouvellement et révocation vérifiés. Quatre erreurs HTTP attendues, aucune autre erreur console ou JavaScript et aucune destination Bearer inattendue. La résolution locale a été adaptée à l'écoute IPv6 d'Angular. Le port cible est vérifié avant les écritures.

Les tests IA simulent Gemini, Claude et Ollama, les pannes et l'absence de moteur. Le navigateur vérifie le message d'indisponibilité puis la rédaction manuelle. Aucun appel externe IA. Le parcours graphique complet de chaque formulaire spécialisé, un build d'image Docker User et une livraison garantie après panne du broker restent non vérifiés. Les données historiques ont été contrôlées en lecture seule (13 profils et présence de l'événement 7 avec mission, inscription et candidature dans l'ancienne démo). Les piles parallèles ont été arrêtées par leurs fichiers stop, volumes conservés.

Les contrôles Git portent sur les fichiers effectivement portés, les valeurs locales connues et les motifs de clés, mots de passe et jetons. Les anciens secrets de démonstration des realms concurrents ou du formulaire User sont exclus. Aucune fusion globale, aucun push. Les commits de portage indiquent leurs sources. Cette version est destinée au développement universitaire local.
