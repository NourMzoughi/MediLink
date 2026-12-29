# Validation intégrale MediLink — 8.13

## Git et périmètre
Le 28 décembre 2026, Team-Sync était propre à 960dab8, sept commits derrière la branche commune. Fetch origin, ascendance 960dab8 → b1c9abc → 3dd1c6f confirmée. Sauvegarde locale backup/medilink-team-before-ms5-2026-12-28 à 960dab8. Fast-forward de Team-Sync à b1c9abc. Worktree MediLink-Full-Integration et branche integration/medilink-full-validation depuis 3dd1c6f. PR #9 fusionnée (b1c9abc). PR #10 ouverte, merged=false et mergeable=true selon l'API GitHub, refs/pull/10/head=3dd1c6f et refs/pull/10/merge=e40b28d. Aucun push ni fusion distante.
Les changements Forum représentent 34 fichiers, MS5 110 fichiers. Les auteurs originaux sont conservés par ascendance. Recherche des valeurs locales et motifs de JWT, clés privées et API dans les huit commits entrants sans correspondance.

```mermaid
flowchart LR
 A[960dab8] --> B[b1c9abc PR 9]
 B --> C[3dd1c6f MS5 PR 10]
 C --> D[full-validation]
```

## Architecture
```mermaid
flowchart LR
 UI[Angular 4200] --> KC[Keycloak 8180]
 UI --> G[Gateway 9000]
 G --> U[User 8081]
 G --> F[Forum 8084]
 G --> B[Blood 8085]
 G --> M[MS5 8086]
 G --> E[Event 8087]
 G --> R[RDV 8090]
 E -->|Feign JWT| U
 F -->|Feign JWT| U
 M -->|Feign JWT identité et clé technique annuaire| U
 M -->|Feign référence consultation| R
 U --> AMQP[RabbitMQ 15675]
 R --> AMQP
 E --> AMQP
 AMQP --> M
 AMQP --> B
 AMQP --> F
 G -.-> N[Eureka 8761]
 E -.-> C[Config 8888]
```

PostgreSQL fictif 15435, bases events, forum, medical distinctes. MySQL User 13309 et RDV 13310. Blood H2 mémoire pour la démo. Keycloak PostgreSQL dédié persistant. MS5 Java 17, Spring Boot 3.3.5, Cloud 2023.0.3, OpenPDF 2.0.3, POI 5.3.0, port 8086, nom Eureka medical-record-service. Configuration locale avec variables d'environnement, pas de starter Config Client. Event conserve import configserver et configuration locale complémentaire. Frontend Angular 17, nouveaux Bootstrap, bootstrap-icons, Chart.js, ng2-charts, CSS MS5 scoped.

## Forum
PR #9 : normalisation NLP (accents, leetspeak, tokens/racines, n-grammes), lexique pondéré FR/arabe/darija/anglais, bayésien naïf entraîné sur CSV fictif (~270 lignes), validation croisée cinq plis. Agrégation locale 55 % lexique + 45 % ML, seuil 50/100 ; LLM facultatif Gemini/Claude/Ollama ou compatible OpenAI, repli local. Aucun fournisseur réel configuré pendant les validations. Un signalement masque le commentaire aux tiers, prévient l'auteur et les modérateurs. Administration approve/delete, statistiques, notifications FLAGGED/MODERATED. Le compteur est local au navigateur, marque la boîte lue à sa fermeture et rafraîchit toutes les dix secondes. Correction de la clé de lecture par sub pour isoler les comptes. Lire [MODERATION_IA](MODERATION_IA.md).

## MS5
Entité MedicalRecord avec patientId, état ACTIVE/ARCHIVED/CLOSED, relations OneToMany vers MedicalHistory, MedicalNote et MedicalDocument. Chaque enfant référence le dossier. Histoire, notes médecin et consultation, documents métadonnées ou fichiers locaux (UUID), recherche/tri/pagination, détail avec enrichissement du profil via Feign, statistiques, exports PDF/Excel, assistant chatbot Groq facultatif. Repositories JPA et spécifications, DTO séparés, contrôleurs et services dédiés. Dockerfile présent, image non construite dans cette étape.
Routes via Gateway /api/medical-records et sous-routes /patient/{id}, /{id}/details, /stats, /export/pdf, /export/excel, /{id}/export/pdf, /{id}/histories, /{id}/notes, /{id}/documents, CRUD des enfants et documents upload/download/file. Chatbot sous préfixe médical, lecture seule avec outils. La clé Groq n'est pas activée ; un fournisseur externe pourrait recevoir des données médicales, politique de confidentialité à définir avant usage réel.

| Rôle | Accès MS5 | Forum | Event |
|---|---|---|---|
| ADMIN actif lié au sub | Gestion complète, export et téléchargement selon politique entrante | Administration | Administration |
| PATIENT | refus 403 | Lecture/réponse | lecture et inscription propre |
| DOCTOR | refus 403 | publication/réponse | lecture |
| VOLUNTEER | refus 403 | lecture/réponse | inscription/candidature propre |
| MODERATOR seul | refus 403 | modération Forum | aucun privilège supplémentaire |
| Sans JWT | refus 401 | refus | refus |

MS5 conserve la politique ADMIN uniquement de la contribution, refus par défaut pour accès patient/médecin à confirmer avec le responsable. Spring Security vérifie signature, issuer, audience et expiration. Correction : appel /internal/users/me avec le JWT, vérification du sub, rôle ADMIN et statut ACTIVE à chaque requête, refus si User indisponible. Références patient/médecin écrites vérifiées actives. Aucun ID navigateur ne définit l'identité. Le navigateur a révélé une duplication Access-Control-Allow-Origin entre Gateway et MS5 (HTTP 200 bloqué). Ajout du filtre DedupeResponseHeader à la route MS5 et exposition Content-Disposition pour les téléchargements. Régression API avec Origin et vérification d’une seule valeur CORS. Contrôles fichiers extension, taille 10 Mio, signatures de contenu, UTF-8 et structure DOCX bornée, chemin normalisé ; téléchargement en pièce jointe octet-stream nosniff. Ce contrôle de format n'est pas une analyse antivirus. Réduction des logs chatbot, messages d'exception et événements de document. Pas de permission ADMIN attribuée à MODERATOR.

## Contrats
User → medilink.events / medilink.user.profile.created.v1 → medical-record.patient-created (création dossier patient). RDV → medical_events_exchange / consultation.completed → medical-record.consultation-completed (note automatique et anti-doublon consultation). MS5 publie après commit, avec risque de perte si broker indisponible. Feign User répertoire technique et identité JWT ; RDV /api/consultations/{id}/reference retourne l'identifiant. Event → Blood/Forum conserve outbox et échanges existants. Blood possède un ancien contrat Feign de vérification du groupe sanguin désactivé par défaut ; MS5 ne fournit pas de groupe sanguin, ce contrat n'est pas validé. Pas de lien médical direct supplémentaire Event/Forum. Ne pas activer ce contrat avant alignement métier.

## Builds
| Module | Tests 8.12A | Tests 8.13 |
|---|---:|---:|
| Eureka | 1 | 1 |
| Config | 1 | 1 |
| Gateway | 15 | 15 |
| User | 16 | 16 |
| Event | 16 | 16 |
| Blood | 14 | 14 |
| Forum | 56 | 71 |
| MS5 | 0 | 6 |
| Total | 119 | 140 |

8/8 Maven clean package réussis (MS5 5 tests après corrections, puis 6 avec test cryptographique local). Angular npm ci, build production et 9/9 tests réussis après correction du compteur. RDV npm ci et compilation réussies, aucun script test. Avertissements CSS de budget/Bootstrap à traiter séparément. npm audit : Angular 69 alertes (5 faibles, 34 modérées, 26 hautes, 4 critiques) dont 10 en production (4 modérées, 6 hautes), RDV 7 (5 modérées, 2 critiques) en production. Contre 67 et 7 en 8.12A. Prévoir traitement compatible dans une étape dédiée, sans migration majeure ici. Tests MS5 : trois tests contrats messaging, contrôle d'accès, stockage et validation JWT (JWK local, issuer/audience/temps/signature). Tests Forum : +15 NLP/ML, IA fournisseur simulé localement et modération. Les métriques du modèle concernent son jeu fictif. La vérification réelle de modération donne exactitude 0,881, précision 0,893, rappel 0,85, F1 0,871, moteur local, LLM désactivé. Le premier script s’est interrompu à l’affichage d’un emoji sous Windows cp1252. Correction UTF-8, vérification du state PKCE, puis 18/18 contrôles réussis.

## Démonstration et conservation
La pile précédente 8.12A était active (eda39b87). Vérification de 2 événements, une mission, une inscription, une candidature et des volumes, arrêt par son fichier stop. Les 13 profils historiques ont été recomptés après redémarrage temporaire du conteneur MySQL historique, puis celui-ci a retrouvé son état arrêté. Les anciens conteneurs et volumes sont conservés, Keycloak et les ressources Event historiques restent en place.
Le log antérieur de 8.12A indique RuntimeError: Demo service stopped unexpectedly. Le mécanisme --background n'a aucun timeout de durée ; il s'arrête si un enfant quitte ou si le fichier stop apparaît. Les anciens logs ne permettent pas d'attribuer avec certitude l'arrêt à un enfant. Le lanceur identifie désormais l'enfant sorti et son code. Lancer via un processus indépendant pour éviter la dépendance à un terminal.

Installer Java 17, Maven, Docker Desktop Linux/Compose, Python, Node compatible Angular 17, npm ; suivre [guide équipe](KEYCLOAK_TEAM_GUIDE.md) pour la configuration et les huit builds. À la racine du worktree, utiliser :
```powershell
$launcher = (Get-Command python.exe).Source
Start-Process -FilePath $launcher -ArgumentList '-u','docs/run-keycloak-security.py','--angular-demo','--background' -WorkingDirectory (Get-Location).Path -WindowStyle Hidden -RedirectStandardOutput "$env:TEMP/medilink-full-demo.log" -RedirectStandardError "$env:TEMP/medilink-full-demo.err.log"
Get-Content "$env:TEMP/medilink-full-demo.log" -Wait
# Après READY, dans un autre terminal
node frontend/tests/keycloak-browser.cjs
python docs/check-forum-moderation.py
```
Ctrl+C arrête uniquement la lecture du journal. Pour arrêter la pile, créer le fichier stop exact imprimé par READY. Le mode parallèle utilise +10000 avec mappage Chromium, uniquement si mémoire suffisante. Le lanceur neutralise les moteurs IA externes dans toutes les démos. Les mots de passe sont dans docker/keycloak/.env ignoré par Git. URLs habituelles : http://localhost:4200/users, /appointments, /blood-donation, /events, /forum, /medical-documents/records, Keycloak http://localhost:8180, Eureka http://localhost:8761 et Gateway http://localhost:9000.

## Validation réelle finale
Deux piles isolées ont été utilisées successivement. La première a passé les API MS5 mais le navigateur a détecté le double en-tête CORS. Après correction et reconstruction Gateway, la seconde passe le test CORS réel (une valeur), les contrôles MS5 et les scénarios Playwright complets (code 0). Les tests de sélecteurs de boutons iconographiques ont été ajustés aux noms accessibles. Le téléchargement Angular privilégie filename* UTF-8. Build Angular et 9 tests rejoués. Le niveau de logs de routage Gateway est désormais INFO dans le code, testé à nouveau via Maven. La démo synthétique en cours utilise le JAR construit juste avant cet ajustement de niveau de logs.

- MS5 réel : User event et dossier unique, identité Feign, 401 anonyme, 403 PATIENT/DOCTOR/VOLUNTEER, ADMIN inactif refusé puis réactivé, consultation RDV et note automatique, consultation invalide refusée, historique et métadonnées CRUD, faux PDF refusé, fichier texte téléversé et relu, export PDF/Excel. MODERATOR simulé par test unitaire.
- Playwright : quatre comptes, responsive, User Management, RDV, Event création/modification/publication, mission, droits, doublons, annulation/réinscription, acceptation/refus, Blood, Forum, brouillon IA non configuré, avertissement et badge signalé, compteur après fermeture de la boîte, administrateur valide le commentaire, accès médical patient refusé. MS5 ADMIN liste et détail, note RDV, création antécédent, upload/download, statistiques. 4 erreurs HTTP attendues, aucune erreur JS inattendue, aucun Bearer vers une destination étrangère, refresh/revocation/logout réels.
- Modération réelle 18/18 à deux reprises après correction UTF-8. Aucun appel IA externe.
- Eureka : huit clients UP, dont les six métiers, Gateway et Config. Event lit classpath:/config/event-volunteer-service.yml. Queues medical-record.patient-created et medical-record.consultation-completed vides après consommation ; trois DLQ existantes vides. RabbitMQ User et Forum alimentés.
- Dernière démo isolée active : READY dans %TEMP%/medilink-security-kk3ki4w4. Arrêt manuel PowerShell : New-Item -ItemType File -Path "$env:TEMP/medilink-security-kk3ki4w4/stop" -Force. Ce chemin spécifique ne s'applique qu'à cette exécution.

## Verdict
PR #10 fusionnable selon Git mais nécessite les correctifs de la branche de validation avant fusion fonctionnelle. Les tests démontrent la base commune avec les six domaines en environnement fictif. Préparation technique séance 9 validée sous réserve de porter ces commits, décider des autorisations médicales, revoir les alertes npm, isoler les accès techniques et les données sensibles, choisir une politique IA et traiter la durabilité de publication/broker. Aucun déploiement réel de données médicales ni dockerisation globale ici. Les anciennes démos sont arrêtées et leurs volumes sont conservés.
