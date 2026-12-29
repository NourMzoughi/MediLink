# blood-donation-service — Microservice Don de Sang & Campagnes de Santé (MediLink)

[![blood-donation-service CI/CD](https://github.com/NourMzoughi/MediLink/actions/workflows/blood-donation-ci.yml/badge.svg)](https://github.com/NourMzoughi/MediLink/actions/workflows/blood-donation-ci.yml)

Microservice Spring Boot gérant les campagnes de santé (`DON_DE_SANG`, `VACCINATION`, `DEPISTAGE`, etc.), l'enregistrement des dons de sang, la règle d'éligibilité des 56 jours et les statistiques par groupe sanguin.

| Élément | Valeur |
|---|---|
| `spring.application.name` | `blood-donation-service` |
| Port par défaut | `8085` |
| Base de données | H2 (`jdbc:h2:file:./data/donsangdb`, console `/h2-console`) |
| Swagger UI | http://localhost:8085/swagger-ui.html |
| Spring Boot / Java | `3.5.6` / `17` (Spring Cloud `2025.0.0`) |

## Endpoints principaux

### Campagnes (`/api/campagnes`)
- `GET /api/campagnes` (paramètre optionnel `?type=DON_DE_SANG`) : lister les campagnes
- `GET /api/campagnes/actives` : campagnes en cours aujourd'hui
- `GET /api/campagnes/{id}` : détail d'une campagne
- `POST /api/campagnes` : créer une campagne
- `PUT /api/campagnes/{id}` : modifier une campagne
- `PATCH /api/campagnes/{id}/statut?statut=EN_COURS` : changer le statut
- `DELETE /api/campagnes/{id}` : supprimer une campagne
- `GET /api/campagnes/{id}/progression` : progression (`donsEffectues / objectifDons`)
- `GET /api/campagnes/{id}/dons` : dons enregistrés dans la campagne
- `POST /api/campagnes/{id}/dons` : enregistrer un don dans la campagne

### Dons (`/api/dons`)
- `GET /api/dons` : lister tous les dons
- `GET /api/dons/{id}` : détail d'un don
- `GET /api/dons/donneur/{donneurId}` : historique des dons d'un donneur
- `GET /api/dons/donneur/{donneurId}/eligibilite` : vérifier le délai de 56 jours
- `GET /api/dons/statistiques` : nombre de dons effectués par groupe sanguin
- `PATCH /api/dons/{id}/statut?statut=ANNULE` : changer le statut d'un don
- `DELETE /api/dons/{id}` : supprimer un don

## Règles métier & Communication synchrone (S6)

- Un don ne peut être enregistré que dans une campagne de type `DON_DE_SANG` non `TERMINEE` et non `ANNULEE`.
- Un donneur doit respecter un délai minimum de **56 jours** depuis son dernier don `EFFECTUE`.
- **OpenFeign (S6)** : avant d'enregistrer un don, `MedicalRecordValidationService` appelle `medical-record-service` (`GET /api/medical-records/patient/{donneurId}`) pour vérifier que le groupe sanguin déclaré correspond au dossier médical.
  - Désactivé par défaut (`MEDICAL_RECORD_VALIDATION_ENABLED=false`) pour permettre le démarrage autonome ; passer à `true` lorsque `medical-record-service` est lancé.

## Communication synchrone avec user-service (OpenFeign)

- Avant d'enregistrer un don, `UserValidationService` appelle `user-service` (`GET /api/users/{donneurId}`).
- Donneur introuvable (404) ou compte non `ACTIVE` → **400** ; `user-service` éteint ou en erreur → **503**.
- Désactivé par défaut (`USER_VALIDATION_ENABLED=false`) ; passer à `true` lorsque `user-service` est lancé.

## Variables d'environnement

| Variable | Défaut | Effet |
|---|---|---|
| `SERVER_PORT` | `8085` | Port HTTP du microservice |
| `EUREKA_ENABLED` | `false` | Active l'enregistrement auprès d'Eureka |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | URL du serveur Eureka |
| `CONFIG_IMPORT` | `optional:configserver:http://localhost:8888` | URL du Config Server |
| `USER_VALIDATION_ENABLED` | `false` | Active la vérification synchrone OpenFeign vers `user-service` (donneur existant et `ACTIVE`) |
| `USER_SERVICE_URL` | *(vide)* | URL directe optionnelle de `user-service` (vide = résolution via Eureka) |
| `MEDICAL_RECORD_VALIDATION_ENABLED` | `false` | Active la vérification synchrone OpenFeign vers `medical-record-service` |
| `MEDICAL_RECORD_SERVICE_URL` | *(vide)* | URL directe optionnelle (vide = résolution via Eureka) |
| `SEED_DATA` | `true` | Insère des campagnes et dons de démonstration au premier démarrage |

## Lancer le service

**En autonome :**
```bash
./mvnw spring-boot:run
```

**Avec l'infrastructure MediLink (Eureka + Config Server + API Gateway) :**
1. Démarrer `eureka-server` (`8761`)
2. Démarrer `config-server` (`8888`)
3. Démarrer `blood-donation-service` avec `EUREKA_ENABLED=true` (`8085`)
4. Démarrer `api-gateway` (`8080`)
5. Tester via la Gateway : `http://localhost:8080/api/campagnes` et `http://localhost:8080/api/dons`

**Lancer les tests :**
```bash
./mvnw test
```

## Import de collectes MediLink

La queue durable `medilink.blood-donation.events.v1` reçoit la clé
`medilink.event-volunteer.health-event.published.v1` de l’exchange topic `medilink.events`.
Charger `RABBITMQ_USER` et `RABBITMQ_PASSWORD` depuis l’environnement local.
Le listener insère l’UUID en inbox et crée dans la même transaction la campagne
DON_DE_SANG lorsque le type source vaut BLOOD_DONATION. Deux contraintes uniques
protègent l’UUID et le numéro de l’événement. Une livraison concurrente en conflit
est retentée après rollback. L’acquittement suit le commit. Après trois essais, le
broker route le message vers `medilink.blood-donation.events.v1.dlq` via
`medilink.blood-donation.dlx`. Les descriptions importées sont limitées à 1000
caractères. Le lieu de secours est la ville. Les dates conservent leur jour local.
L’objectif de dons reste nul. Les campagnes manuelles conservent une source nulle.

Les anciens messages v1 sans détail de publication sont orientés en DLQ pour
réconciliation. La politique d’annulation des campagnes déjà ouvertes aux dons
reste à convenir avec l’équipe Blood Donation.
