# Rapport de validation — Keycloak Angular 8.9 (26 décembre 2026)

## État initial et décisions

Worktree MediLink-Keycloak, branche integration/medilink-with-keycloak, HEAD 7f74e83, avance de 8 commits sur origin/integration/medilink-with-forum. Les modifications locales des étapes 8.1–8.8 étaient présentes (13 fichiers suivis modifiés, 20 fichiers non suivis). Les étapes précédentes ont conservé les 13 profils historiques et produit 72 tests Java réussis.

Angular 17 standalone, configuration injectée dans app.config.ts, Router et HttpClient existants. Aucun service d'authentification, garde ni intercepteur JWT. Le contexte rôle était simulé avec ADMIN par défaut, l'ID 1 ou 101 et un nom fixe. Les services HTTP utilisaient déjà la Gateway 9000, mais avec des chaînes URL réparties entre les composants/services. Events était une liste seule. La sidebar proposait de changer arbitrairement le rôle. Le dashboard et les composants RDV/consultations/disponibilités sont développés. Forum affiche les discussions. User Management, Blood, Medical Record et notifications étaient des écrans d'information. Medical Record est encore absent côté backend.

Choix de keycloak-js 26.2.5 exact, Playwright 1.66.1 en dev, Angular Core 17.3.12 / CLI 17.3.17, TypeScript 5.2.2, Node 24.15.0 / npm 11.12.1. Aucun changement majeur Angular ou Spring. Voir KEYCLOAK_ANGULAR_SETUP.md pour l'architecture, les diagrammes et les commandes.

Le seul ajout backend est le GET /api/users/me protégé par les deux Resource Servers et réutilisant la résolution par sub. Le chemin /internal/users/me reste réservé à Event via Feign. Le profil métier est déterminé par le serveur à partir du JWT. Le client Angular ne crée aucun profil. La route existante du User Service est réutilisée en Gateway, avec une exception GET précise pour les quatre rôles, tandis que les autres routes User restent réservées ADMIN. L'attribut post.logout.redirect.uris est ajouté au realm importable et au client actif.

## Matrice effective et état des modules

| Fonctionnalité | ADMIN | PATIENT | VOLUNTEER | DOCTOR |
|---|---|---|---|---|
| Dashboard, identité et logout | oui | oui | oui | oui |
| Liste et détail Event | tous | PUBLISHED | PUBLISHED | PUBLISHED |
| Création, modification, publication, annulation, suppression Event | oui | — | — | — |
| Missions lecture | toutes | — | événements publiés | — |
| Missions création, modification, suppression | oui | — | — | — |
| Inscriptions lecture | toutes | propres | propres | — |
| Inscription à un événement publié | opérations administratives | propre ID | propre ID | — |
| Confirmation/annulation inscription | toutes | annulation propre | annulation propre | — |
| Candidatures lecture et annulation | toutes | — | propres | — |
| Candidature | opérations administratives | — | propre ID | — |
| Acceptation/refus candidature | oui | — | — | — |
| User /api/users/me | propre | propre | propre | propre |
| User Management, Blood Donation, Forum, RDV, Consultations, Disponibilités, Medical, Notifications | oui | — | — | — |

Les autres modules suivent la politique ADMIN de la Gateway établie en 8.6. Les responsabilités métier détaillées devront être définies avec chacun de leurs propriétaires. Le dashboard non-ADMIN affiche un accès Event sans requête RDV. L'utilisateur non associé, inactif ou dont le rôle diffère n'accède pas aux routes métier.

| Module | Résultat 8.9 |
|---|---|
| Event & Volunteer | Interface fonctionnelle : détail, formulaire création/modification, transitions publication/annulation, suppression, missions, inscriptions, candidatures et gestion ADMIN. Backend détermine la propriété. |
| User | Résolution réelle du profil courant par GET /api/users/me, menu identité. L'écran User Management reste informatif. |
| Blood | Ajout d'une liste de campagnes en lecture depuis la Gateway sur l'écran existant, y compris sourceEventId. Les écritures spécifiques restent le travail du responsable Blood. |
| Forum | Affichage des discussions existant, authentifié. Publication automatique depuis Event vérifiée. Le reste du CRUD Forum reste à intégrer dans Angular. |
| RDV & Consultation | Dashboard, listes et navigation ADMIN testés avec RDV Node réel. Les choix médecins viennent de User (profils DOCTOR actifs), l'ID patient est sélectionné explicitement en ADMIN. Les formulaires métier existants sont conservés. Les écritures RDV/consultations/disponibilités n'ont pas été testées dans le navigateur. |
| Medical Record et Notifications | Écrans informatifs conservés. Pas de nouveau service backend. |

## Résultats réels

### Builds et tests automatiques

| Test | Résultat |
|---|---|
| Installation npm frontend | OK, keycloak-js + Playwright exacts dans lockfile |
| Installation npm RDV et compilation TypeScript | OK |
| Build Angular production | OK |
| Tests Angular Jasmine/Karma | 6/6, 0 échec |
| Gateway clean package | 6/6 tests, BUILD SUCCESS |
| User clean package | 1/1 test, BUILD SUCCESS |
| Autres modules Java | JAR existants de l'étape précédente utilisés ; suites 8.8 non relancées |
| Démonstration isolée Python | READY, quatre logins PKCE, profils Gateway /me et RDV, Event, User, Blood, Forum, CORS vérifiés |
| Playwright Chromium headless | Succès |
| Vérification des données | 13 profils historiques, 0 associés aux quatre comptes démo |
| Contrôle Git | clean diff --check, aucun commit/push, .env ignoré |

Les tests unitaires couvrent la matrice de garde, les URL autorisées/interdites (incluant URL malformée), l'ajout du Bearer avec préservation des en-têtes, le retry unique après 401, l'absence de renouvellement/déconnexion après 403 et la mutualisation des renouvellements simultanés. Ils utilisent des jetons fictifs et un adapter espion.

Le build final produit 458,89 kB de bundle initial et respecte le budget total. Avertissement CSS sidebar 3,01 kB pour un seuil de 2 kB, déjà présent avant 8.9. npm signale 67 vulnérabilités dans l'arbre frontend (4 faibles, 34 modérées, 25 hautes, 4 critiques) et 9 dans RDV (1 faible, 6 modérées, 2 critiques). Leur traitement est distinct de l'intégration et nécessite une revue de dépendances par l'équipe.

### Scénarios navigateur

Le script frontend/tests/keycloak-browser.cjs a exécuté les échanges réels en Chromium headless avec le realm existant. Les tests utilisent une horloge navigateur accélérée pour déclencher le renouvellement et la fin de session, avec réponses réelles du serveur OIDC. Les secrets ne sont jamais imprimés.

| # | Scénario | Résultat |
|---:|---|---|
| 1–4 | Route protégée anonyme, redirection officielle, login ADMIN, retour /events | OK |
| 5 | Identité ADMIN et rôle vérifiés, menu avec username/email pour les quatre rôles, sidebar mobile 390 px | OK |
| 6 | Création Event et modification, puis détail | HTTP 201 / 200 / 200 |
| 7 | Publication | HTTP 200 |
| 8–9 | Campagne Blood et discussion Forum visibles dans Angular | OK |
| 10–12 | Logout ADMIN, login PATIENT, lecture événements | OK |
| 13–14 | Actions admin absentes, accès /events/admin refusé, session PATIENT maintenue | OK |
| 15–16 | Inscription PATIENT puis Mes inscriptions | HTTP 201 et liste visible |
| 17–20 | Logout PATIENT, mission créée par ADMIN, login VOLUNTEER, candidature | OK / HTTP 201 |
| 21 | VOLUNTEER tente GET inscription PATIENT via JWT réel | HTTP 403 |
| 22 | Login DOCTOR, lecture, actions inscription/candidature/admin absentes | OK |
| 23 | Rechargements ADMIN et DOCTOR, identité restaurée | OK |
| 24 | Expiration côté navigateur accélérée, refresh_token HTTP 200 | OK |
| 25 | Révocation de la seule session navigateur de test, refresh échoue, page session expirée | OK |
| 26 | Logout ADMIN complet et retour arrière, également après session expirée | OK |
| 27 | CORS dans les appels navigateur et preflight réel 200 | OK |
| 28 | Console Chromium : zéro pageerror, zéro erreur console inattendue, 2 erreurs HTTP attendues | OK |
| 29 | API métier via Gateway | OK |
| 30 | Interception des requêtes authentifiées, aucun Bearer vers une autre origine | OK |

Les refus d'identifiant étranger en candidature et les rôles/statuts ont aussi été testés par le scénario HTTP réel Python. Le contrôle des droits supplémentaires de la Gateway pour /api/users/me a réussi pour chacun des quatre comptes, 401 sans JWT et 403 PATIENT sur /api/users.

Le dernier scénario de publication navigateur du 26 décembre a produit l'UUID 19ec5757-76d9-4465-8d6d-71fdb381ab56 : Event 6, campagne Blood 9, discussion Forum 6. Les trois journaux contiennent le même UUID. Les essais successifs produisent de nouveaux événements fictifs, sans toucher les bases historiques.

### Corrections rencontrées

- Le premier build échouait sur les exports modernes keycloak-js avec moduleResolution node. Bundler a résolu les types sans changer Angular.
- Le premier parcours navigateur a attendu un libellé de déconnexion exact alors que le bouton possédait une flèche. Le libellé a été clarifié et le parcours complet a réussi.
- Chrome for Testing complet n'a pas capturé Karma à temps. Le Chromium headless shell installé par Playwright a permis d'exécuter les tests. Un test a détecté une URL invalide, désormais traitée par refus (false) et testée. Résultat final 6/6.

Les tests non exécutés incluent le parcours graphique Postman de la séance précédente, CRUD complet des modules des collègues, tests de charge, Firefox/Safari, vérification des politiques de production HTTPS, expiration en temps réel sans accélération. L'accès direct aux services autres qu'Event et aux routes historiques User reste hors protection Resource Server complète. Les JWT de l'ancienne session peuvent rester valides jusqu'à leur expiration côté Resource Server. Le fallback de Forum pour les anciennes enveloppes sans snapshot reste soumis à la limite technique déjà documentée.

## Inventaire exact de l'étape 8.9

Fichiers créés :

- frontend/src/environments/environment.ts
- frontend/src/app/auth/auth.service.ts
- frontend/src/app/auth/auth.interceptor.ts
- frontend/src/app/auth/auth.guard.ts
- frontend/src/app/auth/api-error.ts
- frontend/src/app/auth/session.component.ts
- frontend/src/app/auth/auth.spec.ts
- frontend/src/app/components/events/events.component.html
- frontend/src/app/components/events/events.component.css
- frontend/tests/keycloak-browser.cjs
- docs/KEYCLOAK_ANGULAR_SETUP.md
- docs/KEYCLOAK_ANGULAR_TEST_REPORT.md
- docs/DEMO_KEYCLOAK_ANGULAR.md

Fichiers modifiés (relativement à l'état local initial de 8.9) :

- frontend/package.json
- frontend/package-lock.json
- frontend/tsconfig.json
- frontend/src/app/app.config.ts
- frontend/src/app/app.routes.ts
- frontend/src/app/app.component.ts
- frontend/src/app/app.component.html
- frontend/src/app/components/sidebar/sidebar.component.ts
- frontend/src/app/components/dashboard/dashboard.component.ts
- frontend/src/app/components/events/events.component.ts
- frontend/src/app/components/appointments-hub/appointments-hub.component.ts
- frontend/src/app/components/doctor-availability/doctor-availability.component.ts
- frontend/src/app/components/forum.component.ts
- frontend/src/app/components/microservice-placeholder/microservice-placeholder.component.ts
- frontend/src/app/services/role-context.service.ts
- frontend/src/app/services/event.service.ts
- frontend/src/app/services/appointment.service.ts
- frontend/src/app/services/consultation.service.ts
- frontend/src/app/services/availability.service.ts
- api-gateway/src/main/java/com/medilink/gateway/SecurityConfig.java
- user-service/src/main/java/com/medilink/userservice/config/SecurityConfig.java
- user-service/src/main/java/com/medilink/userservice/controller/InternalIdentityController.java
- docker/keycloak/medilink-realm.json
- docs/run-keycloak-security.py

Les cinq derniers fichiers étaient déjà non suivis de l'étape précédente. Les autres fichiers historiques locaux sont conservés. `git diff --stat` s'applique aux fichiers suivis uniquement ; `git status -sb -uall` affiche aussi les nouveaux fichiers. Vérification du scan des changements : aucune valeur de mot de passe du .env Keycloak et aucune chaîne de JWT détectées. Le diff suivi final avec les étapes précédentes comporte 32 fichiers, 492 insertions et 175 suppressions. HEAD reste 7f74e83.

## État de démonstration

La plateforme de démonstration reste en mode background. Angular http://localhost:4200/events, Keycloak http://localhost:8180, Gateway 9000, User 8081, Event 8087, Blood 8085, Forum 8084, RDV 8090. Les quatre conteneurs isolés de test portent le préfixe medilink-sec-64a873ba. Le script utilise un fichier d'arrêt dans le répertoire temporaire de cette instance :

```powershell
New-Item -ItemType File -Path "$env:TEMP\medilink-security-j0hte84m\stop" -Force
```

Les journaux sont dans %TEMP%/medilink-security-j0hte84m. La séance 8.9 est prête pour la démonstration Event & Volunteer et les lectures des modules intégrés. La sécurisation complète des autres services et le Compose global restent à traiter en collaboration.

Lecture UTF-8 avec Windows PowerShell 5.1 : `Get-Content -Encoding UTF8 docs/KEYCLOAK_ANGULAR_TEST_REPORT.md`.
