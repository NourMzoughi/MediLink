# Présentation MediLink — Angular + Keycloak (5 à 10 minutes)

## Avant la séance

Depuis le worktree, démarrer Keycloak et construire les modules conformément à KEYCLOAK_ANGULAR_SETUP.md. Lancer ensuite :

```powershell
python -u docs/run-keycloak-security.py --angular-demo --background
```

Attendre READY. Angular http://localhost:4200, Gateway http://localhost:9000, Keycloak http://localhost:8180, Eureka http://localhost:8761 et Config http://localhost:8888. Les données métier de test sont séparées des historiques. Les mots de passe des quatre comptes sont dans docker/keycloak/.env.

## Déroulé

| Temps | Action dans le navigateur | Résultat attendu |
|---|---|---|
| 0:00 | Ouvrir /events dans une fenêtre privée | Redirection vers la page officielle Keycloak |
| 0:45 | Connexion admin.medilink | Retour à /events, identité et rôle ADMIN visibles |
| 1:15 | Créer un événement BLOOD_DONATION, titre unique, ville Tunis et dates futures | Création Brouillon, HTTP 201 |
| 2:00 | Modifier la description puis publier | HTTP 200, Publié |
| 2:45 | Ouvrir Don de Sang puis Forum | Campagne liée à l'événement et discussion reçue par RabbitMQ |
| 3:30 | Revenir à Événements et créer une mission | Mission disponible |
| 4:00 | Se déconnecter puis entrer comme patient.medilink | Actions administratives masquées |
| 4:45 | Ouvrir /events/admin directement | Page 403, session conservée |
| 5:15 | Revenir aux événements et s'inscrire | HTTP 201, Mes inscriptions, bouton Inscription en attente désactivé après F5 |
| 6:00 | Déconnexion puis volunteer.medilink | Missions et candidatures accessibles |
| 6:45 | Postuler à la mission créée | HTTP 201, Mes candidatures, bouton Candidature envoyée désactivé après F5 |
| 7:30 | Déconnexion puis doctor.medilink | Événements publiés en lecture |
| 8:00 | Appuyer F5 puis se déconnecter | Session restaurée puis fermée |
| 8:30 | Retour navigateur /events | Keycloak redemande la connexion |

Les réponses 401, 403, 200 et 201 sont visibles dans la colonne Status du réseau du navigateur. Éviter d'ouvrir les détails des en-têtes d'authentification devant le public.

```mermaid
sequenceDiagram
    participant A as ADMIN Angular
    participant G as Gateway
    participant E as Event
    participant R as RabbitMQ
    participant B as Blood
    participant F as Forum
    A->>G: POST /api/events + JWT
    G->>E: création DRAFT
    E-->>A: 201
    A->>G: PATCH /api/events/id/status?status=PUBLISHED
    G->>E: publication autorisée
    E-->>A: 200
    E->>R: HealthEventPublished + UUID
    R->>B: Création campagne
    R->>F: Création discussion
```

À la fin, créer le fichier stop indiqué dans READY (voir KEYCLOAK_ANGULAR_SETUP.md). Les autres projets et volumes historiques sont indépendants du lanceur.

Lecture UTF-8 sous Windows PowerShell 5.1 : `Get-Content -Encoding UTF8 docs/DEMO_KEYCLOAK_ANGULAR.md`.
