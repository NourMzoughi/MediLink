-- ============================================================================
-- MediLink - Appointment & Consultation Microservice Database
-- Target RDBMS : MySQL 8.0+ (compatible with MySQL Workbench)
-- Database     : rdv_consultation_db
--
-- Entities:
--   1. appointments          (Booking core entity)
--   2. appointment_forms     (1-to-1 pre-consultation questionnaire)
--   3. consultations         (1-to-1 medical diagnosis & prescription)
--   4. doctor_availabilities (Weekly availability slots per doctor)
--
-- Note: patientId and doctorId are logical references to the User microservice
-- (no cross-database foreign key, per microservice database-per-service pattern).
-- ============================================================================

CREATE DATABASE IF NOT EXISTS `rdv_consultation_db`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `rdv_consultation_db`;

-- ----------------------------------------------------------------------------
-- Optional: Create dedicated microservice user (matches .env.example)
-- Uncomment and run as root if you want a dedicated DB user instead of root.
-- ----------------------------------------------------------------------------
-- CREATE USER IF NOT EXISTS 'rdv_user'@'localhost' IDENTIFIED BY 'rdv_password';
-- GRANT ALL PRIVILEGES ON `rdv_consultation_db`.* TO 'rdv_user'@'localhost';
-- FLUSH PRIVILEGES;

-- ----------------------------------------------------------------------------
-- 1. Table: appointments
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `appointments` (
  `id`              INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `patientId`       INT UNSIGNED NOT NULL COMMENT 'Referenced from User microservice',
  `doctorId`        INT UNSIGNED NOT NULL COMMENT 'Referenced from User microservice',
  `appointmentDate` DATE NOT NULL,
  `startTime`       TIME NOT NULL,
  `endTime`         TIME NOT NULL,
  `reason`          VARCHAR(255) NOT NULL,
  `status`          ENUM('PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED') NOT NULL DEFAULT 'PENDING',
  `createdAt`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updatedAt`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

  PRIMARY KEY (`id`),
  INDEX `idx_appointments_patientId` (`patientId`),
  INDEX `idx_appointments_doctorId` (`doctorId`),
  INDEX `idx_appointments_status` (`status`),
  INDEX `idx_appointments_doctor_date` (`doctorId`, `appointmentDate`, `startTime`),
  CONSTRAINT `chk_appointments_time` CHECK (`endTime` > `startTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Patient-doctor appointment bookings';

-- ----------------------------------------------------------------------------
-- 2. Table: appointment_forms (1-to-1 with appointments)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `appointment_forms` (
  `id`                 INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `appointmentId`      INT UNSIGNED NOT NULL,
  `symptoms`           TEXT NOT NULL COMMENT 'Reported symptoms by the patient',
  `allergies`          TEXT NULL COMMENT 'Known allergies',
  `currentMedications` TEXT NULL COMMENT 'Currently taken medications',
  `medicalHistory`     TEXT NULL COMMENT 'Relevant past medical conditions / surgeries',
  `reasonForVisit`     TEXT NOT NULL COMMENT 'Detailed reason for the appointment',
  `submittedAt`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_appointment_forms_appointmentId` (`appointmentId`),
  CONSTRAINT `fk_appointment_forms_appointment`
    FOREIGN KEY (`appointmentId`)
    REFERENCES `appointments` (`id`)
    ON DELETE CASCADE
    ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Pre-consultation questionnaires linked 1-to-1 with appointments';

-- ----------------------------------------------------------------------------
-- 3. Table: consultations (1-to-1 with appointments)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `consultations` (
  `id`               INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `appointmentId`    INT UNSIGNED NOT NULL,
  `diagnosis`        TEXT NOT NULL COMMENT 'Doctor medical diagnosis',
  `notes`            TEXT NOT NULL COMMENT 'Consultation notes and observations',
  `prescription`     TEXT NULL COMMENT 'Medicines and dosage prescribed',
  `consultationDate` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `createdAt`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updatedAt`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_consultations_appointmentId` (`appointmentId`),
  CONSTRAINT `fk_consultations_appointment`
    FOREIGN KEY (`appointmentId`)
    REFERENCES `appointments` (`id`)
    ON DELETE CASCADE
    ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Medical consultation records and prescriptions linked 1-to-1 with appointments';

-- ----------------------------------------------------------------------------
-- 4. Table: doctor_availabilities
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `doctor_availabilities` (
  `id`          INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `doctorId`    INT UNSIGNED NOT NULL COMMENT 'Referenced from User microservice',
  `dayOfWeek`   ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
  `startTime`   TIME NOT NULL,
  `endTime`     TIME NOT NULL,
  `isAvailable` TINYINT NOT NULL DEFAULT 1,
  `createdAt`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updatedAt`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_doctor_availabilities_doctor_day` (`doctorId`, `dayOfWeek`),
  INDEX `idx_doctor_availabilities_doctorId` (`doctorId`),
  CONSTRAINT `chk_doctor_availabilities_time` CHECK (`endTime` > `startTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Weekly availability schedule per doctor';
