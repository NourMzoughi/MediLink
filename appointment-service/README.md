# Appointment & Consultation Microservice (`appointment-service`)

Microservice de gestion des **Rendez-vous, Questionnaires Pré-Consultation, Consultations Médicales et Disponibilités** (Express.js + TypeScript + MySQL + Swagger UI + Eureka + RabbitMQ).

## Entités MySQL (`rdv_consultation_db`)
- **`Appointment`** (`appointments`) — Réservations (date, horaire, motif, statut `PENDING | CONFIRMED | CANCELLED | COMPLETED`).
- **`AppointmentForm`** (`appointment_forms`) — Questionnaire pré-consultation (symptômes, allergies, médicaments, antécédents, raison).
- **`Consultation`** (`consultations`) — Diagnostic, notes cliniques et ordonnance du médecin.
- **`DoctorAvailability`** (`doctor_availabilities`) — Créneaux hebdomadaires des médecins.

## Démarrage rapide
1. Copier `.env.example` vers `.env` et renseigner vos identifiants MySQL locaux.
2. Installer les dépendances et lancer le serveur :
   ```bash
   npm install
   npm run dev
   ```
3. Accès :
   - **API :** `http://localhost:8090`
   - **Swagger UI :** `http://localhost:8090/api-docs`
   - **Health (Eureka) :** `http://localhost:8090/health`
