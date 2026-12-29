-- ============================================================================
-- MediLink - Appointment & Consultation Microservice Seed Data
-- Run AFTER 01_schema.sql in MySQL Workbench.
-- Safe to re-run on an existing database (uses INSERT IGNORE with fixed IDs).
-- ============================================================================

USE `rdv_consultation_db`;

-- ----------------------------------------------------------------------------
-- 1. Doctor Availabilities (doctors 1, 2, 3 from User microservice)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `doctor_availabilities`
  (`id`, `doctorId`, `dayOfWeek`, `startTime`, `endTime`, `isAvailable`)
VALUES
  (1, 1, 'MONDAY',    '08:30:00', '16:30:00', 1),
  (2, 1, 'WEDNESDAY', '09:00:00', '17:00:00', 1),
  (3, 1, 'FRIDAY',    '08:30:00', '13:00:00', 1),
  (4, 2, 'TUESDAY',   '09:00:00', '16:00:00', 1),
  (5, 2, 'THURSDAY',  '09:00:00', '16:00:00', 1),
  (6, 3, 'MONDAY',    '10:00:00', '18:00:00', 1),
  (7, 3, 'SATURDAY',  '09:00:00', '12:30:00', 0);

-- ----------------------------------------------------------------------------
-- 2. Appointments (covers all 4 statuses: PENDING, CONFIRMED, COMPLETED, CANCELLED)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `appointments`
  (`id`, `patientId`, `doctorId`, `appointmentDate`, `startTime`, `endTime`, `reason`, `status`)
VALUES
  (1, 101, 1, '2026-12-05', '10:00:00', '10:30:00', 'Douleurs thoraciques et essoufflement', 'COMPLETED'),
  (2, 102, 1, '2026-12-30', '09:30:00', '10:00:00', 'Contrôle tension artérielle',           'CONFIRMED'),
  (3, 103, 2, '2026-12-31', '11:00:00', '11:30:00', 'Fièvre persistante et toux sèche',      'PENDING'),
  (4, 101, 3, '2026-12-18', '14:00:00', '14:30:00', 'Éruption cutanée bras droit',           'CANCELLED'),
  (5, 104, 2, '2026-12-22', '15:00:00', '15:30:00', 'Bilan médical annuel',                  'COMPLETED');

-- ----------------------------------------------------------------------------
-- 3. Pre-Consultation Forms (1-to-1 with appointments)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `appointment_forms`
  (`id`, `appointmentId`, `symptoms`, `allergies`, `currentMedications`, `medicalHistory`, `reasonForVisit`)
VALUES
  (1, 1, 'Palpitations et fatigue depuis 3 jours', 'Pénicilline', 'Paracétamol 1g', 'Hypertension artérielle', 'Contrôle cardiologique complet'),
  (2, 2, 'Légers maux de tête le matin',           NULL,          'Amlodipine 5mg', 'Hypertension suivie',     'Ajustement du traitement'),
  (3, 3, 'Fièvre 38.5°C et toux depuis 48h',       'Aspirine',    NULL,             NULL,                      'Consultation générale urgente'),
  (4, 4, 'Rougeurs et démangeaisons',              'Pollen',      NULL,             'Eczéma léger',            'Avis dermatologique'),
  (5, 5, 'Aucun symptôme particulier',             NULL,          NULL,             'Aucun antécédent majeur', 'Visite de routine annuelle');

-- ----------------------------------------------------------------------------
-- 4. Consultations (1-to-1 with COMPLETED appointments)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `consultations`
  (`id`, `appointmentId`, `diagnosis`, `notes`, `prescription`, `consultationDate`)
VALUES
  (1, 1, 'Tachycardie sinusale bénigne', 'Tension 120/80, ECG normal, repos conseillé.', 'Magnésium B6 - 1 comprimé/jour pendant 30 jours', '2026-12-05 10:35:00'),
  (2, 5, 'État de santé général satisfaisant', 'Bilan sanguin prescrit à titre préventif.', NULL, '2026-12-22 15:25:00');
