# MediLink
MediLink is a web-based medical appointment management platform that connects patients and doctors, allowing patients to search for doctors, book appointments, and receive notifications. Built using a microservices architecture.

## Ports

| Component | Port |
|---|---|
| api-gateway | 8080 |
| eureka-server | 8761 |
| **medical-record-service (MS5)** | **8086** |
| medical-record-front (Angular) | 4200 |
| RabbitMQ (AMQP / UI) | 5672 / 15672 |
| PostgreSQL (MS5 database) | 5432 |
| Already taken by teammates | 8084, 8085, 8087, 8088, 8090 |

---

## MS5 · Medical Record & Documents (`medical-record-service`)

Spring Boot 3.3 · Java 17 · PostgreSQL · Eureka · OpenFeign + Resilience4j · RabbitMQ · Swagger · OpenPDF · Apache POI · Groq AI.
**All medical data is fictitious (educational project).**

### Entities

| Entity | Attributes |
|---|---|
| MedicalRecord | id, patientId, createdAt, updatedAt, status (ACTIVE / ARCHIVED / CLOSED) |
| MedicalHistory | id, recordId, conditionName, description, diagnosedAt |
| MedicalDocument | id, recordId, documentType, fileName, storageKey, uploadedAt (+ contentType, fileSize) |
| MedicalNote | id, recordId, consultationId, doctorId, content, createdAt |

Relations: MedicalRecord 1–N MedicalHistory, 1–N MedicalDocument, 1–N MedicalNote (JPA, cascade delete).
`patientId`, `doctorId` and `consultationId` are plain ids that reference the other microservices (no cross-database foreign key).

### Run locally

1. Start **PostgreSQL** (port 5432) and put your `postgres` password in `application-local.yml` (`spring.datasource.password`). The database `medilink_medical_records` is created automatically at startup.
2. (Optional) Start **RabbitMQ**: `docker compose -f docker/docker-compose.yml up -d rabbitmq`. Without it the service still works and only logs warnings.
3. Run `eureka-server`, then `medical-record-service`, then `api-gateway` (from IntelliJ, or `mvn spring-boot:run` in each folder).
4. Frontend: `cd medical-record-front`, then `npm install`, then `npm start` and open http://localhost:4200.

- Swagger: http://localhost:8086/swagger-ui.html
- Eureka dashboard: http://localhost:8761
- Through the gateway: http://localhost:8080/api/medical-records

Demo data (7 fictitious records) is inserted on first start (`app.seed.enabled`).

### Groq chatbot key (never committed)

1. Get a key at https://console.groq.com/keys
2. Put it in `medical-record-service/src/main/resources/application-local.yml`:
   ```yaml
   groq:
     api-key: gsk_xxx
   ```
   This file is **git-ignored** (`**/application-local.yml`). A template is committed as `application-local.yml.example`.
3. Restart the service. The key stays in the backend; the Angular app only calls `/api/medical-records/chatbot`.

The assistant uses Groq **tool calling**: the model can call read-only functions that query the database (`search_records`, `get_record_details`, `get_patient_records`, `search_history_by_condition`, `search_documents`, `get_notes`, `get_statistics`). It cannot modify anything.

### REST API (base `/api/medical-records`)

| Method | Path | Description |
|---|---|---|
| GET | `/` | Paged search. Params: `search`, `status`, `from`, `to`, `patientId`, `page`, `size`, `sortBy`, `direction` |
| GET | `/{id}` · `/{id}/details` | Record · record + histories + documents + notes + patient info (Feign) |
| GET | `/patient/{patientId}` | Records of a patient |
| POST · PUT · DELETE | `/` · `/{id}` · `/{id}` | CRUD |
| PATCH | `/{id}/status` | Change status |
| GET · POST | `/{recordId}/histories` | List (search/sort) · add antecedent |
| GET · PUT · DELETE | `/histories/{id}` | Antecedent CRUD (`GET /histories` = global search) |
| GET · POST | `/{recordId}/documents` | List (search/type/sort) · add metadata-only document |
| POST | `/{recordId}/documents/upload` | Multipart upload (`file`, `documentType`, `fileName`) |
| GET · PUT · DELETE | `/documents/{id}` | Document CRUD · `PUT /documents/{id}/file` replaces the file |
| GET | `/documents/{id}/download` · `/documents/patient/{patientId}` | Download file · documents of a patient |
| GET · POST | `/{recordId}/notes` | List (search/doctor/sort) · add note |
| GET · PUT · DELETE | `/notes/{id}` | Note CRUD · `GET /notes/doctor/{doctorId}` |
| GET | `/stats` | Statistics (totals, by status, per month, top conditions, docs by type, notes per doctor) |
| GET | `/export/pdf` · `/export/excel` | Export the filtered/sorted list |
| GET | `/{id}/export/pdf` | Full single-record PDF report |
| POST | `/chatbot` | `{ "message": "...", "history": [{ "role": "user", "content": "..." }] }` |

### Communication between microservices

**Synchronous (OpenFeign + Eureka + Resilience4j circuit breaker)**

| Client | Call | Used for |
|---|---|---|
| `UserClient` → `user-service` | `GET /api/users/{id}` (expects `firstName`, `lastName`, `email`) | Check the patient/doctor exists, show the patient name in record details |
| `AppointmentClient` → `appointment-service` | `GET /api/consultations/{id}` | Check the consultation exists when adding a note |

If a service is offline, the fallback is used and MS5 keeps working. If it answers 404, the id is rejected; set `app.remote.validate-references=false` to disable this check.

**Asynchronous (RabbitMQ, topic exchange `medilink.events`)**

Published by MS5 (JSON `{type, recordId, patientId, data, occurredAt}`):

| Routing key | When |
|---|---|
| `medical-record.created` | A record is created |
| `medical-record.status-changed` | A record's status changes |
| `medical-document.uploaded` | A document is added |
| `medical-note.added` | A note is added |

Consumed by MS5, from queue `medical-record.consultation-completed`, routing key `consultation.completed`. The appointment-service should publish:
```json
{ "consultationId": 12, "appointmentId": 5, "patientId": 3, "doctorId": 101, "summary": "Follow-up OK" }
```
MS5 then automatically adds a note to the patient's active record, and creates the record if the patient has none.
To test it, open the RabbitMQ UI → Exchanges → `medilink.events` → Publish message with routing key `consultation.completed` and the JSON above.

### Frontend features (Angular 18)

- Live search with no button (debounce of 300 ms), with filters (status, dates, document type, doctor) that apply instantly
- Sorting by clicking any column header (asc/desc), plus pagination
- Records CRUD, plus a details page with tabs for History / Documents (upload, download) / Notes, each with inline CRUD
- PDF and Excel export of the filtered list, and a PDF report for one record
- Statistics dashboard (Chart.js)
- Floating AI assistant (Groq) on every page

### Docker

```bash
# build the jars first (in eureka-server, api-gateway, medical-record-service)
mvn clean package -DskipTests
cd docker && docker compose up -d --build
```
