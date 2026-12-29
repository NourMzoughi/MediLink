# MediLink — Event & Volunteer avancé (8.15A)

## Audit et isolation

Version initiale 8.14, af94064. Branche de sauvegarde backup/medilink-before-event-advanced et nouveau worktree C:\Users\user\Desktop\AWD\MediLink-Event-Advanced, branche feature/event-volunteer-advanced. Fetch réalisé sans intégrer les contributions distantes. Le module Event avait déjà CRUD, verrouillage pessimiste, contraintes uniques, contrôle des profils actifs liés au sub, outbox RabbitMQ et Feign vers User. Les listes exposaient les contrats non paginés dont la visibilité était filtrée après chargement. Le frontend présentait quatre listes sur une longue page, sans recherche backend, statistiques ni exports. Les modules RDV, MS5 et Billing ont inspiré la navigation, les cartes, les tableaux et les graphiques. Les règles métier existantes et les anciennes API sont conservées.

## Architecture

```mermaid
flowchart LR
  A[Angular: onglets, filtres, pages] --> G[Gateway JWT]
  G --> C[AdvancedEventController]
  C --> I[Identity actif / Feign User]
  C --> S[SearchService Criteria]
  C --> K[EventAnalytics agrégations PostgreSQL]
  C --> X[EventReports PDF / XLSX]
  X --> S
  S --> P[(PostgreSQL Event)]
  K --> P
  G --> B[Services CRUD existants]
  B --> O[Outbox RabbitMQ]
  O --> F[Blood / Forum]
```

SearchService utilise Criteria avec comptage SQL distinct, projections des colonnes, sous-requêtes corrélées de capacité et statut personnel, critères de visibilité et propriété avant pagination, tri et comptage. Aucun appel Feign par ligne. Identity reste la source de l'identité et du rôle. Les nouveaux index JPA sur statut/date, relations et userId sont additifs. Les requêtes métier d'écriture restent dans les services existants.

## API

Base http://localhost:9000/api (Event direct 8087). JWT Keycloak dans Authorization Bearer.

| Endpoint GET | Accès |
|---|---|
| /events/search | ADMIN tous ; PATIENT, DOCTOR, VOLUNTEER publiés |
| /missions/search | ADMIN toutes ; VOLUNTEER missions d'événements publiés |
| /registrations/search | ADMIN toutes ; PATIENT et VOLUNTEER leurs propres inscriptions |
| /applications/search | ADMIN toutes ; VOLUNTEER ses propres candidatures |
| /events/statistics | ADMIN |
| /events/export, /missions/export | ADMIN |
| /registrations/export | ADMIN toutes ; PATIENT / VOLUNTEER leurs propres inscriptions |
| /applications/export | ADMIN toutes ; VOLUNTEER ses propres candidatures |
| /events/{id}/export, /events/statistics/export | ADMIN |

MODERATOR seul et profils inactifs refusés. Anonyme 401, rôle interdit 403, filtre/tri invalide 400. Les contrats de conflit 409 des écritures demeurent. Filtres de propriété et visibilité appliqués avant comptage, page et export.

| Paramètre | Sens |
|---|---|
| keyword | Titre, description, ville, lieu pour événements ; titre/description pour missions. Casse et accents latins normalisés via translate, % et _ littéraux. |
| status | Statut événement / parent mission / inscription / candidature |
| type, city | Événement uniquement ; ville exact normalisé |
| startDate, endDate | ISO YYYY-MM-DD inclusif sur date de début, d'inscription ou de candidature |
| minCapacity, maxCapacity | Capacité événement ou bénévoles requis, entiers positifs ou zéro |
| available | true place libre, false complet, événement/mission |
| period | upcoming (début futur) ou past (fin passée) |
| eventId | Événement, mission liée, inscription liée |
| missionId | Candidature liée |
| userId | Filtrage des inscriptions/candidatures, intersecté avec propriété |
| sort | champ,asc ou champ,desc ; liste blanche par ressource, id secondaire |
| page, size | page index 0, taille 1–50 ; UI 5/10/20/50 |
| format | pdf ou xlsx pour exports |

Tri événements title/startDate/city/capacity/status/id ; missions title/startTime/requiredVolunteers/id ; inscriptions registeredAt/status/eventId/id ; candidatures appliedAt/status/missionId/id. Les anciens JSON listes et mutations restent stables. La réponse paginée contient content, totalElements, totalPages, page, size, first, last. Le filtre à venir et la disponibilité des missions respectent la fermeture des inscriptions/candidatures dès le début de la ressource. Les projections enrichies comprennent occupied, availablePlaces et ownStatus pour les ressources concernées, ainsi que titres de relations sans données d'identité supplémentaires.

Exemples :

```text
GET /api/events/search?keyword=ecole&city=Tunis&status=PUBLISHED&minCapacity=5&page=0&size=5&sort=title,asc
GET /api/missions/search?available=true&sort=startTime,asc
GET /api/registrations/search?status=CONFIRMED&size=10
GET /api/applications/search?missionId=3&status=PENDING
GET /api/events/statistics?startDate=2026-12-01&endDate=2026-12-31
GET /api/events/export?status=PUBLISHED&sort=title,asc&format=xlsx
GET /api/events/1/export?format=pdf
```

## Indicateurs et graphiques

KPI globaux indépendants des pages de recherche. Les statistiques utilisent la date de début de l'événement ou mission, registeredAt ou appliedAt selon la série. Pas de date de création événement inventée. Sélection 7, 30, 90 jours, année, période personnalisée ou toutes les dates. Dates inclusives, intervalles incohérents refusés.

- Nombre d'événements : tous statuts. Publiés : PUBLISHED.
- Inscriptions actives : PENDING + CONFIRMED. Seules les CONFIRMED occupent les places selon les règles existantes.
- Missions disponibles : événement PUBLISHED, début futur, requiredVolunteers supérieur aux candidatures ACCEPTED.
- Candidatures en attente : PENDING.
- Remplissage global : 100 × somme des CONFIRMED des événements PUBLISHED à capacité strictement positive / somme de leurs capacités. Zéro si dénominateur nul.
- Répartition types, statuts et villes : événements par date de début.
- Séries mensuelles : toutes inscriptions/candidatures par date de dépôt, mois sans ligne absent de la série.
- Répartition des candidatures par statut : date de dépôt.
- Top cinq : nombre de PENDING/CONFIRMED des événements de la période, id comme départage. Remplissage par événement publié : CONFIRMED / capacité, zéro si capacité nulle.

Les agrégations sont SQL PostgreSQL, sans pagination. Les graphiques ont une alternative textuelle via détails. Chart.js déjà dans le lockfile, module Event chargé à la demande pour conserver le budget initial Angular.

## Interface

Onglets Événements, Missions, Inscriptions, Candidatures, Statistiques selon le rôle. SearchToolbarComponent (Reactive Forms, debounce 350 ms), PaginationComponent, EventKpisComponent, EventStatisticsComponent, EventChartComponent, EventResultsComponent, MissionResultsComponent et ParticipationTableComponent réutilisé pour inscriptions/candidatures. Les paramètres de navigation conservent onglet, filtres, tri, page, taille, vue, période statistique ; le filtre profil reste en mémoire. switchMap annule la requête précédente. Tableaux scrollables localement, actions métier existantes, menu secondaire événement, progressions de capacité, vue cartes/tableau. La création de mission est accessible depuis l'événement. La recherche et l'export utilisent des contrats réels.

## Export

OpenPDF 2.0.3 (MPL 2.0 / LGPL 2.1), Apache POI 5.3.0 (Apache 2.0), versions déjà utilisées par MS5 et licences vérifiées dans leurs POM Maven locaux. PDF paysage, titre MediLink, en-têtes colorés et répétés, pagination en pied de page, dates, filtre, résultats et totaux. XLSX avec feuille Rapport et Résultats, en-tête bleu, filtre, ligne figée, dates et nombres natifs, textes en cellules chaîne (aucune formule issue de l'utilisateur). Accents latins. Les exports utilisent un snapshot de lecture et les filtres/tri de recherche, ignorent page/size, limite medilink.event.export-limit (2000 par défaut) avec 413 si dépassée. Fiche événement avec description, rapport statistique avec KPI et séries. Pas de JWT, secrets, informations médicales ou noms personnels inutiles. Les profils sont représentés par ID.

## Démonstration

Depuis le nouveau worktree, préparer la pile comme dans le guide 8.14, puis démarrer en processus indépendant :

```powershell
$launcher = (Get-Command python.exe).Source
Start-Process -FilePath $launcher -ArgumentList '-u','docs/run-keycloak-security.py','--angular-demo','--event-advanced-demo','--background' -WorkingDirectory (Get-Location).Path -WindowStyle Hidden -RedirectStandardOutput "$env:TEMP/815-full-demo.log" -RedirectStandardError "$env:TEMP/815-full-demo.err.log"
Get-Content "$env:TEMP/815-full-demo.log" -Wait
```

Attendre READY. Le paramètre --event-advanced-demo crée huit événements fictifs variés, missions et inscriptions/candidatures, dans les bases isolées du lanceur. Ouvrir http://localhost:4200/events. ADMIN : rechercher « Atelier fictif », filtrer type/ville, choisir 5 résultats, trier, alterner cartes et tableau, exporter, ouvrir statistiques et changer la période. PATIENT : chercher événements publiés et ouvrir Mes inscriptions. VOLUNTEER : missions et candidatures personnelles. DOCTOR : consultation événements. Les identifiants locaux sont dans docker/keycloak/.env ignoré par Git.

Pour arrêter, créer uniquement le fichier stop annoncé à READY. Les volumes restent présents.

## Validation et conservation

### Builds et tests

| Module | 8.14 | 8.15A |
|---|---:|---:|
| Eureka | 1 | 1 |
| Config | 1 | 1 |
| Gateway | 15 | 15 |
| User | 16 | 16 |
| Event & Volunteer | 16 | 19 |
| Blood | 14 | 14 |
| Forum | 71 | 71 |
| Medical Records | 8 | 8 |
| Billing | 6 | 6 |
| Total Java | 148 | 151 |
| Angular | 9 | 12 |
| Modération | 18 | 18 |

Les neuf modules Maven ont été compilés avec leurs tests. PostgreSQL et RabbitMQ Testcontainers utilisés réellement pour Event. Les trois nouveaux tests d'intégration regroupent de nombreuses assertions : recherche multicritère et accents, échappement %, tri ascendant/descendant, taille maximale, dates/capacité invalides, pages, période, visibilité, propriété, disponibilités, agrégation et remplissage, ouverture PDF par PdfReader et relecture XLSX via Apache POI, données numériques et traductions, refus et absence de création outbox à la lecture. MODERATOR seul testé avec un JWT simulé. Les tests métier historiques demeurent.

Les installations npm ci Angular, RDV et React, compilations de production Angular/RDV/React et 12 tests Angular sont réussis. RDV n'a pas de script de test unitaire. Aucun changement des lockfiles JavaScript. La collection Postman complémentaire est fournie ; Newman séparé et un essai de charge au-delà de 2000 lignes n’ont pas été exécutés. Les routes sont contrôlées réellement par le lanceur et Playwright. Les budgets CSS et initial Angular produisent des avertissements et le chargement différé du module a ramené le bundle initial sous la limite d'erreur existante.

Le premier parcours réel isolé a atteint READY et validé les sept services, quatre logins PKCE, CORS, Event/User, publications Blood/Forum, MS5, RDV et Billing. Il a généré les huit événements fictifs. Modération Forum 18/18. Playwright complet a validé le responsive sans débordement, navigation, recherche, filtres combinés, pagination/F5, tri, cartes/tableau, PDF/XLSX, huit graphiques et période, CRUD et missions, propriété, droits directs et Gateway, renouvellement JWT réel et révocation/déconnexion, ainsi que les scénarios historiques Billing/MS5/Forum/User/Blood/RDV. Quatre erreurs HTTP attendues, zéro autre erreur console et aucune erreur JS inattendue.

Les premiers essais avaient révélé un champ de pagination réinitialisé par le debounce après application d'un filtre et des graphiques recréés à chaque cycle de détection ; correction par comparaison des filtres et références de données stables, rendu Chart.js hors Zone et sans animation. Les sélecteurs de test ont été adaptés aux onglets et aux libellés accessibles sans retirer d'assertions. Le parcours complet a ensuite réussi.

### Données et Git

La démonstration 8.14 (medilink-sec-88f80eea) a été arrêtée via son fichier stop après vérification de six événements, six missions, deux inscriptions et deux candidatures. Ses cinq volumes demeurent attachés. Les 13 profils MySQL historiques ont été recomptés en lecture seule, puis le conteneur historique a retrouvé son état arrêté. Keycloak et son PostgreSQL, le PostgreSQL historique Event et RabbitMQ historique restent en place. La première pile 8.15A (medilink-sec-adc05fe6) a été arrêtée pour reconstruire la version finale après relevé de 10 événements, 5 missions, 8 inscriptions et 5 candidatures fictives. Les cinq volumes demeurent conservés. La pile intermédiaire medilink-sec-d79f4280 a également atteint READY puis été arrêtée proprement pour aligner la disponibilité sur le contrôle de date de début du service métier. Ses cinq volumes sont attachés et conservés.

### Limites

npm ci signale 69 vulnérabilités Angular (4 faibles, 34 modérées, 27 élevées, 4 critiques), 7 RDV (5 modérées, 2 critiques) et 0 React. Prévoir la résolution des vulnérabilités npm historiques et la sécurité directe restant à traiter sur Blood et RDV avant production. Les dates sont locales sans fuseau explicite comme les contrats existants ; les séries mensuelles n'inventent pas de points sans données. Le statut mission représente le statut de son événement et non une nouvelle colonne métier. Les exports sont limités à 2000 lignes par défaut et les noms utilisateurs restent des identifiants autorisés, sans appels Feign par ligne. Les fonctionnalités futures calendrier, liste d'attente, présence, QR, certificats, ML, NLP et IA restent pour 8.15B–8.15E. Pas de paiement réel, pas de fournisseur IA externe, pas de migration majeure ni dockerisation globale.

### Vérification finale de la démonstration

La pile finale est démarrée dans ce worktree (processus indépendant 32360, conteneurs fictifs medilink-sec-bf984c55). Le lanceur a atteint READY avec toutes les validations réelles. La modération finale a donné 18/18 et Playwright complet code 0. L'authentification PKCE, les quatre rôles, les refus directs et Gateway, les nouveaux exports, le renouvellement et la révocation JWT sont validés. Les logs d'erreur du lanceur sont vides. Après les parcours, Angular /events retourne HTTP 200 ; Eureka enregistre les sept services métier, Config et Gateway UP. PostgreSQL fictif contient 11 événements, 6 missions, 9 inscriptions et 6 candidatures après le second parcours navigateur final. Les trois DLQ métier relevées sont à zéro ; les files consommées Blood, Forum et MS5 sont à zéro. Les files historiques de notifications sans consommateur (Forum 27, User 15, notifications_queue 2) et billing_pharmacy_queue (1) demeurent une limite d'intégration connue des autres modules.

| Service | Port |
|---|---:|
| Angular | 4200 |
| Keycloak | 8180 |
| Eureka | 8761 |
| Config | 8888 |
| Gateway | 9000 |
| User | 8081 |
| Forum | 8084 |
| Blood | 8085 |
| MS5 | 8086 |
| Event | 8087 |
| Appointment | 8090 |
| Billing | 8091 |
| RabbitMQ fictif | 15675 |
| PostgreSQL fictif | 15435 |
| MySQL User / RDV / Billing fictifs | 13309 / 13310 / 13311 |

Arrêt exact de cette exécution :

```powershell
New-Item -ItemType File -Path "$env:TEMP\medilink-security-6s53j9ye\stop" -Force
```

Logs locaux : %TEMP%/815-definitive-demo.log, %TEMP%/815-definitive-demo.err.log, %TEMP%/815-browser-definitive.log, %TEMP%/815-moderation-definitive.log, %TEMP%/815-event-definitive.log, %TEMP%/815-ng-definitive.log, %TEMP%/815-karma-definitive.log. Les ressources isolées et historiques ont été conservées. Après la vérification visuelle, la barre de recherche a été affinée pour aligner les boutons et rendre les libellés lisibles ; la sélection visible de taille de page a été synchronisée, avec assertion 10 initialement puis 5 après F5. Le build Angular, les 12 tests unitaires et le parcours Playwright complet ont été rejoués avec succès sur cette dernière version. Les captures ont été actualisées. Logs finaux : %TEMP%/815-ng-final-verified.log, %TEMP%/815-karma-final-verified.log, %TEMP%/815-browser-final-verified.log. Aucun autre défaut JavaScript inattendu.

### Captures de la démonstration réelle

![Tableau de bord Event avancé](assets/event-815a/event-dashboard.png)

![Statistiques Event avancées](assets/event-815a/event-statistics.png)

### Commits et inventaire

- c5a70dc : recherche, statistiques, exports, sécurité et tests backend.
- ea7dcc3 : interface Angular, composants réutilisables, navigation et tests unitaires.
- 8e8759d : données fictives du lanceur et couverture navigateur.
- d7cc21b : disposition des filtres et synchronisation de la taille de page, avec assertion navigateur.

Le worktree de référence est MediLink-Event-Advanced, branche feature/event-volunteer-advanced. Aucun push, aucune fusion distante, branche main à daa86e6 et version 8.14 inchangée à af94064.

Scan final : 40 fichiers modifiés ou créés inspectés, aucune valeur de secret local ni motif de clé réelle détecté ; le .env est ignoré.

Fichiers modifiés ou créés par rapport à 8.14 :

- `README.md`
- `docs/EVENT_ADVANCED_815A_REPORT.md`
- `docs/Event-Advanced-815A.postman_collection.json`
- `docs/KEYCLOAK_TEAM_GUIDE.md`
- `docs/assets/event-815a/event-dashboard.png`
- `docs/assets/event-815a/event-statistics.png`
- `docs/run-keycloak-security.py`
- `event-volunteer-service/pom.xml`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/AdvancedEventController.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/EventAnalytics.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/EventReports.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/SearchFilter.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/SearchPage.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/advanced/SearchService.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/config/Identity.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/entity/EventRegistration.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/entity/HealthEvent.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/entity/VolunteerApplication.java`
- `event-volunteer-service/src/main/java/com/medilink/eventvolunteer/entity/VolunteerMission.java`
- `event-volunteer-service/src/test/java/com/medilink/eventvolunteer/EventVolunteerServiceApplicationTests.java`
- `frontend/src/app/app.routes.ts`
- `frontend/src/app/components/events/advanced-search.spec.ts`
- `frontend/src/app/components/events/advanced-search.ts`
- `frontend/src/app/components/events/event-chart.component.ts`
- `frontend/src/app/components/events/event-kpis.component.ts`
- `frontend/src/app/components/events/event-results.component.html`
- `frontend/src/app/components/events/event-results.component.ts`
- `frontend/src/app/components/events/event-results.css`
- `frontend/src/app/components/events/event-statistics.component.ts`
- `frontend/src/app/components/events/events.component.css`
- `frontend/src/app/components/events/events.component.html`
- `frontend/src/app/components/events/events.component.ts`
- `frontend/src/app/components/events/mission-results.component.html`
- `frontend/src/app/components/events/mission-results.component.ts`
- `frontend/src/app/components/events/pagination.component.ts`
- `frontend/src/app/components/events/participation-table.component.ts`
- `frontend/src/app/components/events/search-toolbar.component.ts`
- `frontend/src/app/models/health-event.ts`
- `frontend/src/app/services/event.service.ts`
- `frontend/tests/keycloak-browser.cjs`
