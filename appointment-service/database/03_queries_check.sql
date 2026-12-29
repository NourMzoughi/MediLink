-- ============================================================================
-- MediLink - Verification Queries for MySQL Workbench
-- Run after 01_schema.sql and 02_seed.sql to inspect the database.
-- ============================================================================

USE `rdv_consultation_db`;

-- 1. List all tables in the schema
SHOW TABLES;

-- 2. Row counts per table
SELECT 'appointments' AS table_name, COUNT(*) AS row_count FROM `appointments`
UNION ALL
SELECT 'appointment_forms', COUNT(*) FROM `appointment_forms`
UNION ALL
SELECT 'consultations', COUNT(*) FROM `consultations`
UNION ALL
SELECT 'doctor_availabilities', COUNT(*) FROM `doctor_availabilities`;

-- 3. Full view of appointments with their form and consultation
SELECT
  a.id AS appointment_id,
  a.patientId,
  a.doctorId,
  a.appointmentDate,
  a.startTime,
  a.endTime,
  a.status,
  a.reason,
  f.symptoms,
  f.allergies,
  c.diagnosis,
  c.prescription
FROM `appointments` a
LEFT JOIN `appointment_forms` f ON f.appointmentId = a.id
LEFT JOIN `consultations` c     ON c.appointmentId = a.id
ORDER BY a.appointmentDate DESC, a.startTime ASC;

-- 4. Weekly schedule per doctor
SELECT
  doctorId,
  dayOfWeek,
  startTime,
  endTime,
  isAvailable
FROM `doctor_availabilities`
ORDER BY
  doctorId ASC,
  FIELD(dayOfWeek, 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY');
