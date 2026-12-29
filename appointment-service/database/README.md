# Appointment Microservice Database (`rdv_consultation_db`) — MySQL Workbench Setup

This folder contains the standalone MySQL 8.0 database setup for **`appointment-service`** only. It matches the Sequelize models in [`../src/models/`](../src/models/).

## Files

| File | Purpose |
| --- | --- |
| [`01_schema.sql`](./01_schema.sql) | Creates `rdv_consultation_db` and the 4 tables (`appointments`, `appointment_forms`, `consultations`, `doctor_availabilities`) with PKs, FKs, unique keys, indexes, and `CHECK` constraints. |
| [`02_seed.sql`](./02_seed.sql) | Inserts sample data covering all appointment statuses (`PENDING`, `CONFIRMED`, `CANCELLED`, `COMPLETED`), forms, consultations, and doctor schedules. Safe to re-run (`INSERT IGNORE`). |
| [`03_queries_check.sql`](./03_queries_check.sql) | Verification queries to inspect tables, row counts, joins, and weekly schedules. |

## Schema Overview

```text
appointments (1) ──── (0..1) appointment_forms   [FK: appointmentId, UNIQUE, ON DELETE CASCADE]
appointments (1) ──── (0..1) consultations       [FK: appointmentId, UNIQUE, ON DELETE CASCADE]
doctor_availabilities                            [UNIQUE: (doctorId, dayOfWeek)]
```

> `patientId` and `doctorId` are logical references to the User microservice (no cross-database foreign key).

## Step-by-Step in MySQL Workbench 8.0

1. **Open MySQL Workbench** and connect to your local MySQL 8.0 instance (e.g., `Local instance MySQL80`, port `3306`).
2. **Create the database & tables:**
   - Go to **File → Open SQL Script…** and select `appointment-service/database/01_schema.sql`.
   - Click the **Execute** icon (lightning bolt) or press `Ctrl+Shift+Enter`.
   - *(Optional)* Uncomment the `CREATE USER` / `GRANT` / `FLUSH PRIVILEGES` lines in `01_schema.sql` if you want to use the dedicated `rdv_user` credentials from [`../.env.example`](../.env.example).
3. **Refresh schemas:**
   - In the left **Schemas** panel, click the refresh icon — you should see `rdv_consultation_db` with 4 tables.
4. **Insert sample data (optional):**
   - Open `02_seed.sql` and execute it (`Ctrl+Shift+Enter`).
5. **Verify everything:**
   - Open `03_queries_check.sql` and execute it (`Ctrl+Shift+Enter`) to confirm row counts, joins, and schedules.
6. **Generate the EER Diagram (optional):**
   - Go to **Database → Reverse Engineer…** (`Ctrl+R`).
   - Select your local connection → select `rdv_consultation_db` → complete the wizard to generate the visual ERD inside Workbench (you can save it via **File → Save Model** as `.mwb`).

## Notes for Connecting `appointment-service` Later

- Copy `appointment-service/.env.example` to `appointment-service/.env` and update `DB_USER` / `DB_PASSWORD` to match your MySQL Workbench user (`rdv_user` if you created it, or `root` with your local password).
- `DB_NAME` should remain `rdv_consultation_db`.
