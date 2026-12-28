# MediLink — intégration Billing et MS5 (8.14)

## Réconciliation Git

La branche locale `integration/medilink-team-billing-validation` est dans `C:\Users\user\Desktop\AWD\MediLink-Billing-Integration`. La sauvegarde `backup/medilink-before-billing-2026-12-28` conserve 97aeed4 (59fff9d, 9775f42, 97aeed4). Base commune 3dd1c6f. Le fetch a confirmé 217044c (1c95103, e9296fc, 217044c), contributions ToumyAhmed et alaa-bou. PR #10 ouverte, non fusionnée, fusionnabilité non déterminée à la consultation. Merge à deux parents. Le conflit ChatbotService a été résolu fonctionnellement. Les corrections CORS sont consolidées, les routes RDV/MS5 et le lanceur isolé conservés. Aucun push.

## Audit et intégration

Billing arrivait dans un projet Spring autonome, port 8081 en conflit avec User, configuration locale MySQL, API sans sécurité commune, validation des références et transitions insuffisante, frontend React avec appels directs, composants Rabbit hors du package scanné. La contribution PDF, les entités, le scoring heuristique et les écrans React restent intégrés. Java 17, Spring Boot 4.2.0 et Spring Cloud 2026.0.0 sont alignés sur User. OpenPDF 2.0.3. Config Server, Eureka, Actuator, OpenAPI, Feign, JWT et MySQL dédiés. Les mots de passe de configuration sont fournis par l'environnement du lanceur. Aucun secret réel ajouté.

## Architecture et ports

```mermaid
flowchart TD
  A[Angular 4200] --> G[Gateway 9000]
  R[React Billing isolé] --> G
  A --> K[Keycloak 8180]
  R --> K
  G --> U[User 8081]
  G --> E[Event 8087]
  G --> B[Blood 8085]
  G --> F[Forum 8084]
  G --> D[RDV 8090]
  G --> M[MS5 8086]
  G --> I[Billing 8091]
  I --> U
  I --> D
  I --> DB[(MySQL Billing 13311)]
  E --> Q[RabbitMQ 15675]
  Q --> B
  Q --> F
  Q --> M
  G -.-> S[Eureka 8761 / Config 8888]
```

| Service | Port | Données |
|---|---:|---|
| Angular | 4200 | APIs Gateway |
| Keycloak | 8180 | PostgreSQL historique dédié |
| Eureka / Config | 8761 / 8888 | configuration centralisée |
| Gateway | 9000 | routage |
| User | 8081 | MySQL fictif 13309 |
| Event & Volunteer | 8087 | PostgreSQL fictif 15435 |
| Blood Donation | 8085 | H2 mémoire |
| Forum | 8084 | PostgreSQL fictif 15435 |
| Appointment | 8090 | MySQL fictif 13310 |
| Medical Records | 8086 | PostgreSQL fictif 15435, fichiers temporaires |
| Billing | 8091 | MySQL fictif 13311 |
| RabbitMQ | 15675 | courtier fictif |
| React Billing preview | 5173 | validation isolée seulement |

## Fonctions et permissions

Factures, recherche et filtres, lignes facultatives mais si présentes leur total doit correspondre, détail, PDF, historique des paiements, score de risque et assistant local. BigDecimal, validation DTO, unicité numéro de facture et référence paiement, verrou pessimiste de la facture, paiement partiel ou complet, statut PAID dérivé. Le paiement COMPLETED est immuable. Une facture avec paiements enregistrés est protégée. Le remboursement et la facturation automatique nécessitent un contrat métier validé.

| Action | ADMIN actif | PATIENT actif | DOCTOR / VOLUNTEER / MODERATOR seul |
|---|---|---|---|
| Lister, lire et PDF facture | Oui | Ses factures | Refus |
| Créer, modifier, supprimer facture / lignes | Oui | Refus | Refus |
| Lire / enregistrer paiements fictifs | Oui | Refus | Refus |
| Risque, assistant local | Oui | Refus | Refus |

JWT signé, issuer medilink, audience medilink-api, expiration, rôles et sub. Profil actif vérifié par User. Accès direct et Gateway contrôlés. Patient déterminé par le profil lié au sub. Réponses 401, 403, 400, 404, 409 selon la situation. La permission MODERATOR seule ne donne aucun accès Billing.

| API Gateway | Méthodes |
|---|---|
| /api/invoices | GET POST |
| /api/invoices/{id} | GET PUT DELETE |
| /api/invoices/{id}/items | GET |
| /api/invoices/{id}/pdf | GET |
| /api/payments | GET POST |
| /api/payments/{id} | GET PUT DELETE (états finaux protégés) |
| /api/risk/invoices/{id}, /api/risk/at-risk | GET |
| /api/chat | POST |

Swagger Billing direct sur /swagger-ui/index.html selon les règles de sécurité locales. L'interface Angular /billing utilise le guard et intercepteur existants. Le React original conserve les écrans et les assets, utilise le client public Keycloak commun et la Gateway, avec contrôle ADMIN. Son lockfile est ajouté.

### Contrats

OpenFeign User /internal/users/me (JWT) et directory (clé interne) vérifient l'identité et le patient actif. Appointment /api/consultations/{id}/reference conserve le contrat MS5 ; pour Billing, la clé interne et l'identifiant patient sont contrôlés par RDV et seules les références concordantes sont retournées. Aucun abonnement automatique à une consultation. Les composants Rabbit de test sont désormais sous le package Spring et le profil rabbit-test. Les propriétaires Billing/RDV doivent définir le futur contrat de facturation/remboursement et les propriétaires Billing/User la politique des éventuelles délégations. Les événements Event/Blood/Forum et les contrats MS5 restent inchangés.

### IA

MS5 conserve l'historique et la détection multilingue du diabète, le retry de parsing et la sécurité des fichiers. Groq est explicitement désactivé par défaut et le lanceur neutralise les clés d'environnement. Le scoring Billing repose sur des règles heuristiques, son chatbot sur des données locales. Aucun paiement réel, fournisseur externe ni modèle téléchargé. Les éventuels usages IA réels requièrent validation explicite de la confidentialité.

## Démarrage et arrêt

Dans PowerShell, depuis le nouveau worktree :

```powershell
docker compose --env-file docker/keycloak/.env -f docker/keycloak-compose.yml up -d
python -u docs/run-keycloak-security.py --angular-demo --background
```

Le lanceur exige les JAR compilés, node_modules Angular/RDV et les images locales. Préparer les modules Maven avec `mvn -f <module>/pom.xml clean verify`, puis `npm.cmd ci --prefix frontend`, `npm.cmd ci --prefix appointment-service`, `npm.cmd run build --prefix appointment-service`. Le chemin stop est imprimé à READY. Créer ce fichier uniquement pour arrêter la démonstration, les volumes restent conservés. Le realm et ses quatre comptes sont partagés ; les identifiants locaux figurent dans `docker/keycloak/.env` ignoré par Git.

Ouvrir http://localhost:4200, se connecter ADMIN, choisir Facturation, créer une facture avec un patient fictif et des lignes, enregistrer un paiement fictif partiel puis complet, télécharger le PDF. Tester PATIENT sur ses factures et DOCTOR/VOLUNTEER sur leurs modules. Ouvrir http://localhost:8761 pour les inscriptions Eureka. Keycloak http://localhost:8180, Gateway http://localhost:9000.

## Conservation et limites

La démonstration temporaire 8.13 a été arrêtée proprement pour la mémoire (16 Go) après relevé de 3 événements, 3 missions, 2 inscriptions et 2 candidatures. Les 13 profils MySQL historiques ont été vérifiés en lecture. Les volumes historiques, Keycloak, son PostgreSQL, les worktrees et main sont conservés. Les nouvelles opérations utilisent exclusivement des données fictives dans des bases distinctes.

Les accès directs Blood et RDV demeurent une dette de sécurité historique ; la référence Billing RDV est protégée par la clé commune. Le partage d'une branche de développement est distinct d'une validation de déploiement. Avant séance 9 : réduire les vulnérabilités npm, isoler les réseaux, gérer les secrets et TLS, sécuriser les accès directs restants, observer les files/DLQ, contractualiser remboursements et automatisation, tester sauvegarde/restauration. Les paiements restent fictifs.

## Résultats de validation

### Builds et tests automatisés

| Module | Tests Java | Résultat |
|---|---:|---|
| Eureka | 1 | OK |
| Config | 1 | OK |
| Gateway | 15 | OK |
| User | 16 | OK |
| Event & Volunteer | 16 | OK |
| Blood | 14 | OK |
| Forum | 71 | OK |
| MS5 | 8 | OK |
| Billing | 6 | OK |
| Total | 148 | 0 échec, 0 erreur, 0 ignoré |

Les neuf builds Maven ont réussi. Les nouveaux tests finaux MS5 (fournisseur désactivé, simulation HTTP locale et retry) et Billing (paiements concurrents) ont également réussi. Angular npm ci, build production et tests 9/9 ; RDV npm ci et compilation TypeScript OK, aucun script de test disponible ; React npm ci et build de production OK, connexion et affichage réel des factures/paiements vérifiés via navigateur isolé (résolution locale de l'origine 4200 vers preview 5173, sans modifier le realm). Le preview a été arrêté. Modération Forum 18/18.

| Indicateur | 8.13 | 8.14 |
|---|---:|---:|
| Modules métier | 6 | 7 |
| Builds Maven | 8 | 9 |
| Tests Java | 140 | 148 |
| Tests Angular | 9 | 9 |
| Modération | 18 | 18 |

### Contrôles de la pile réelle

Le lanceur a atteint READY. Eureka retourne UP pour Gateway, Config et les sept microservices métier. Quatre connexions PKCE, User et RDV, propriété Event, publication Blood et Forum, notifications, rôles et accès directs Forum, CORS, MS5 (références, événements, fichiers, historique, PDF, Excel), Billing (profil actif, rôles, propriété, références, lignes, doublons, paiement partiel/complet, risque, chatbot et PDF) réussis. Le test technique Rabbit Billing est inaccessible hors profil. Les trois DLQ métier observées ont zéro message (Blood, Forum, User). Les queues Blood/Forum/MS5 consommées ont zéro message au relevé. Les queues notifications non consommées ont des messages ; billing_pharmacy_queue a un message sans consommateur. Ce dernier contrat nécessite clarification RDV/Billing. Aucune intégration de facturation automatique revendiquée.

### Audits npm

| Projet | npm audit | Production |
|---|---|---|
| Angular | 69 (4 faibles, 35 modérées, 26 élevées, 4 critiques) | 10 (4 modérées, 6 élevées) |
| RDV | 7 (5 modérées, 2 critiques) | Voir audit local |
| React | 0 | 0 |

Les vulnérabilités existantes nécessitent traitement avant déploiement ; aucune migration majeure Angular ni correction forcée des lockfiles existants.

### Démonstration active

Le lanceur indépendant a démarré la pile 8.14. Stop exact de cette exécution :

```powershell
New-Item -ItemType File -Path "$env:TEMP\medilink-security-0pphnn7y\stop" -Force
```

Logs : `%TEMP%\814-full-demo.log`, `%TEMP%\814-full-demo.err.log`, `%TEMP%\medilink-security-0pphnn7y`. Vérifications navigateur : `%TEMP%\814-browser-final3.log`, `%TEMP%\814-react-browser.log`. Les conteneurs fictifs portent le préfixe medilink-sec-88f80eea. Les volumes historiques demeurent en place. Le scan des 64 fichiers stagés ne trouve aucune valeur de secret local ni motif de clé réelle. Le .env est ignoré.

### Playwright Angular

Parcours complet réussi : quatre logins, responsive, Event création/modification/publication et missions, Blood, Forum, User, MS5 historique et documents, Billing ADMIN création/risque/paiement/PDF, PATIENT propriétaire sans création et facture étrangère absente, inscriptions/candidatures/permissions, modération, renouvellement JWT réel, révocation et expiration, retour après déconnexion, destination JWT et absence d’erreur JavaScript inattendue. Quatre erreurs HTTP attendues, zéro autre erreur console. Les premiers essais ont révélé un sélecteur de test trop strict, un fichier de démonstration au nom répétitif et une action de détail/risque pouvant se chevaucher ; ils ont été corrigés en conservant les assertions.

## Inventaire des changements

Les chemins suivants sont ceux du merge par rapport à 97aeed4, en plus des trois documents README.md, docs/KEYCLOAK_TEAM_GUIDE.md et ce rapport.

- `api-gateway/src/main/java/com/medilink/gateway/SecurityConfig.java`
- `api-gateway/src/main/resources/application.yml`
- `appointment-service/src/routes/consultation.routes.ts`
- `billing-frontend/index.html`
- `billing-frontend/package-lock.json`
- `billing-frontend/package.json`
- `billing-frontend/src/App.css`
- `billing-frontend/src/App.jsx`
- `billing-frontend/src/Chatbot.css`
- `billing-frontend/src/Chatbot.jsx`
- `billing-frontend/src/RiskPage.jsx`
- `billing-frontend/src/api.js`
- `billing-frontend/src/assets/hero.png`
- `billing-frontend/src/assets/react.svg`
- `billing-frontend/src/assets/vite.svg`
- `billing-frontend/src/index.css`
- `billing-frontend/src/main.jsx`
- `billing-frontend/vite.config.js`
- `billing-service/pom.xml`
- `billing-service/src/main/java/com/healthcare/billing/BillingServiceApplication.java`
- `billing-service/src/main/java/com/healthcare/billing/client/AppointmentClient.java`
- `billing-service/src/main/java/com/healthcare/billing/client/UserClient.java`
- `billing-service/src/main/java/com/healthcare/billing/config/BillingIdentity.java`
- `billing-service/src/main/java/com/healthcare/billing/config/RabbitMQConfig.java`
- `billing-service/src/main/java/com/healthcare/billing/config/SecurityConfig.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/BillingErrors.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/ChatController.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/InvoiceController.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/PaymentController.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/RabbitTestController.java`
- `billing-service/src/main/java/com/healthcare/billing/controller/RiskController.java`
- `billing-service/src/main/java/com/healthcare/billing/dto/InvoiceRequest.java`
- `billing-service/src/main/java/com/healthcare/billing/dto/PaymentRequest.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/Invoice.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/InvoiceItem.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/InvoiceStatus.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/Payment.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/PaymentMethod.java`
- `billing-service/src/main/java/com/healthcare/billing/entity/PaymentStatus.java`
- `billing-service/src/main/java/com/healthcare/billing/messaging/RabbitTestListener.java`
- `billing-service/src/main/java/com/healthcare/billing/repository/InvoiceItemRepository.java`
- `billing-service/src/main/java/com/healthcare/billing/repository/InvoiceRepository.java`
- `billing-service/src/main/java/com/healthcare/billing/repository/PaymentRepository.java`
- `billing-service/src/main/java/com/healthcare/billing/service/BillingRules.java`
- `billing-service/src/main/java/com/healthcare/billing/service/InvoicePdfService.java`
- `billing-service/src/main/java/com/healthcare/billing/service/InvoiceService.java`
- `billing-service/src/main/java/com/healthcare/billing/service/PaymentService.java`
- `billing-service/src/main/java/com/healthcare/billing/service/References.java`
- `billing-service/src/main/java/com/healthcare/billing/service/RiskService.java`
- `billing-service/src/main/resources/application.properties`
- `billing-service/src/test/java/com/healthcare/billing/BillingIntegrationTest.java`
- `billing-service/src/test/java/com/healthcare/billing/BillingServiceApplicationTests.java`
- `billing-service/src/test/java/com/healthcare/billing/config/JwtValidationTest.java`
- `billing-service/src/test/resources/application.properties`
- `config-server/src/main/resources/config/billing-service.properties`
- `docs/run-keycloak-security.py`
- `frontend/src/app/app.routes.ts`
- `frontend/src/app/components/billing/billing.component.ts`
- `frontend/src/app/components/sidebar/sidebar.component.ts`
- `frontend/src/app/medical/services/chatbot.service.ts`
- `frontend/tests/keycloak-browser.cjs`
- `medical-record-service/src/main/java/tn/esprit/medilink/medicalrecord/chatbot/ChatbotService.java`
- `medical-record-service/src/main/java/tn/esprit/medilink/medicalrecord/chatbot/ChatbotTools.java`
- `medical-record-service/src/test/java/tn/esprit/medilink/medicalrecord/chatbot/ChatbotOfflineTest.java`
