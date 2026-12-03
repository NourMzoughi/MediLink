# MS5 – Swagger test guide (what to fill in each endpoint)

Open **http://localhost:8086/swagger-ui.html** (PostgreSQL and `medical-record-service` must be running).

How to use Swagger: click an endpoint → **Try it out** → fill the fields below → **Execute** → check the **status code** and the **Response body**.

> The ids below assume a fresh database with the 7 seeded demo records (ids 1 → 7, patients 1 → 7, doctors 101 → 104).
> If your ids are different, run `GET /api/medical-records` first and use the ids you see.
> Ids you create yourself are written as **{newId}**: copy them from the response of the POST.

Allowed values:

| Field | Values |
|---|---|
| `status` (record) | `ACTIVE`, `ARCHIVED`, `CLOSED` |
| `documentType` / `type` | `PRESCRIPTION`, `LAB_RESULT`, `IMAGING`, `REPORT`, `CERTIFICATE`, `OTHER` |
| `direction` | `asc`, `desc` |
| Upload file extensions | pdf, png, jpg, jpeg, txt, doc, docx (max 10 MB) |
| Dates | `yyyy-MM-dd`, e.g. `2024-01-15` |

Sort fields (`sortBy`):

| Entity | Allowed `sortBy` |
|---|---|
| Record | `id`, `patientId`, `createdAt`, `updatedAt`, `status` |
| History | `id`, `conditionName`, `diagnosedAt` |
| Document | `id`, `fileName`, `documentType`, `uploadedAt`, `fileSize` |
| Note | `id`, `doctorId`, `consultationId`, `createdAt` |

Any other `sortBy` value falls back to the default sort, so it does not cause an error.

---

## Suggested order (full scenario in 5 minutes)

1. Create a record (patient 50) → note its **{newId}**
2. Add 1 history, 1 document (upload), 1 note to it
3. `GET /{newId}/details` → you see the record with its 3 children (the join)
4. Update each child, change the record status
5. Search / sort / stats / exports / chatbot
6. Delete one child, then the record (its remaining children are deleted with it, cascade)

---

## 1. MedicalRecord (`medical-record-controller`)

### POST `/api/medical-records`: create  → expect **201**
```json
{ "patientId": 50, "status": "ACTIVE" }
```
`status` is optional (default `ACTIVE`). Copy the `id` from the response → **{newId}**.

Error tests:
- `{ "status": "ACTIVE" }` → **400** "patientId is required"
- `{ "patientId": -3 }` → **400** (must be positive)
- `{ "patientId": 50, "status": "WRONG" }` → **400** (invalid enum)

> `patientId` is checked against user-service through Feign. While user-service is offline, the fallback accepts any id. If user-service is online and answers 404, you get an error saying the patient doesn't exist.

### GET `/api/medical-records`: dynamic search + sort + pagination → **200**
| Try | Fields to fill |
|---|---|
| All | nothing (defaults: page 0, size 10, sortBy createdAt, desc) |
| Search a condition inside histories | `search` = `diabetes` → patients 1 and 6 |
| Search a doctor note text | `search` = `iron` |
| Search by patient id | `search` = `4` |
| Filter by status | `status` = `ARCHIVED` |
| Date range (createdAt) | `from` = `2024-01-01`, `to` = `2030-12-31` |
| One patient | `patientId` = `2` |
| Sort | `sortBy` = `patientId`, `direction` = `asc` |
| Pagination | `page` = `0`, `size` = `3` → check `totalPages` |

### GET `/api/medical-records/{id}` → **200**
`id` = `1`. Try `id` = `99999` → **404**.

### GET `/api/medical-records/{id}/details`: the join → **200**
`id` = `1` → record + `histories[]` + `documents[]` + `notes[]` + `patient` (patient comes from user-service; `"available": false` while it is offline).

### GET `/api/medical-records/patient/{patientId}` → **200**
`patientId` = `1`

### PUT `/api/medical-records/{id}`: update → **200**
`id` = {newId}
```json
{ "patientId": 51, "status": "ACTIVE" }
```

### PATCH `/api/medical-records/{id}/status` → **200**
`id` = {newId}
```json
{ "status": "ARCHIVED" }
```
Error test: `{}` → **400**.

### DELETE `/api/medical-records/{id}` → **204**
`id` = {newId} (do this at the very end). Then `GET /{newId}` → **404**, and its histories/documents/notes are gone too.

---

## 2. MedicalHistory (`medical-history-controller`)

### POST `/api/medical-records/{recordId}/histories` → **201**
`recordId` = {newId} (or `1`)
```json
{
  "conditionName": "Hypertension",
  "description": "Diagnosed during routine check-up",
  "diagnosedAt": "2024-03-10"
}
```
Copy `id` → **{historyId}**.

Error tests:
- `{ "conditionName": "" }` → **400** "conditionName is required"
- `"diagnosedAt": "2099-01-01"` → **400** "diagnosedAt cannot be in the future"
- `recordId` = `99999` → **404**

### GET `/api/medical-records/{recordId}/histories` → **200**
`recordId` = `4`; try `search` = `migraine`; `sortBy` = `conditionName`, `direction` = `asc`.

### GET `/api/medical-records/histories`: global search → **200**
| Try | Fields |
|---|---|
| Condition across all records | `search` = `asthma` → records 2 and 7 |
| Diagnosed in a period | `from` = `2020-01-01`, `to` = `2024-12-31` |
| One record only | `recordId` = `4` |
| Sort | `sortBy` = `diagnosedAt`, `direction` = `asc` |

### GET `/api/medical-records/histories/{id}` → **200**
`id` = {historyId}

### PUT `/api/medical-records/histories/{id}` → **200**
`id` = {historyId}
```json
{
  "conditionName": "Hypertension stage 1",
  "description": "Under treatment, controlled",
  "diagnosedAt": "2024-03-10"
}
```

### DELETE `/api/medical-records/histories/{id}` → **204**
`id` = {historyId}

---

## 3. MedicalDocument (`medical-document-controller`)

### POST `/api/medical-records/{recordId}/documents/upload`: real file → **201**
`recordId` = {newId}
- `file`: click **Choose File** and pick any small `.pdf` / `.png` / `.txt`
- `documentType` = `LAB_RESULT`
- `fileName` = `blood-test-2024.pdf` (optional; the original file name is used if empty)

The response has `"hasFile": true`, plus `storageKey` (UUID), `contentType` and `fileSize`. Copy `id` → **{docId}**.
Error test: upload an `.exe` or `.zip` → **400** (extension not allowed).

### POST `/api/medical-records/{recordId}/documents`: metadata only (no file) → **201**
`recordId` = {newId}
```json
{ "documentType": "PRESCRIPTION", "fileName": "prescription-metformin.pdf" }
```
The response has `"hasFile": false`. Error test: `{ "fileName": "x.pdf" }` → **400** "documentType is required".

### GET `/api/medical-records/{recordId}/documents` → **200**
`recordId` = `1`; try `type` = `LAB_RESULT`, `search` = `glyc`, `sortBy` = `fileName`.

### GET `/api/medical-records/documents`: global search → **200**
`search` = `report`, or `type` = `IMAGING`, `sortBy` = `uploadedAt`, `direction` = `desc`.

### GET `/api/medical-records/documents/patient/{patientId}` → **200**
`patientId` = `1`

### GET `/api/medical-records/documents/{id}` → **200**
`id` = {docId}

### GET `/api/medical-records/documents/{id}/download` → **200**
`id` = {docId} → Swagger shows a **Download file** link. A seeded or metadata-only document has no file, so it returns **404**.

### PUT `/api/medical-records/documents/{id}`: rename / retype → **200**
`id` = {docId}
```json
{ "documentType": "REPORT", "fileName": "blood-test-2024-final.pdf" }
```

### PUT `/api/medical-records/documents/{id}/file`: replace the file → **200**
`id` = {docId}, `file` = choose another file → `fileSize` / `contentType` change.

### DELETE `/api/medical-records/documents/{id}` → **204**
`id` = {docId} (the file is also removed from `uploads/`).

---

## 4. MedicalNote (`medical-note-controller`)

### POST `/api/medical-records/{recordId}/notes` → **201**
`recordId` = {newId}
```json
{
  "consultationId": 20,
  "doctorId": 101,
  "content": "Patient seen today. Blood pressure 12/8, continue treatment."
}
```
`consultationId` is optional. You can remove the line. Copy `id` → **{noteId}**.

Error tests:
- without `doctorId` → **400** "doctorId is required"
- `"content": ""` → **400** "content is required"

> `doctorId` is checked against user-service and `consultationId` against appointment-service (Feign). While those services are offline, the fallback accepts the ids.

### GET `/api/medical-records/{recordId}/notes` → **200**
`recordId` = `1`; try `doctorId` = `101`, `search` = `glycemia`, `sortBy` = `createdAt`.

### GET `/api/medical-records/notes`: global search → **200**
`search` = `vaccine`, or `doctorId` = `104`, `sortBy` = `doctorId`, `direction` = `asc`.

### GET `/api/medical-records/notes/doctor/{doctorId}` → **200**
`doctorId` = `101`

### GET `/api/medical-records/notes/{id}` → **200**
`id` = {noteId}

### PUT `/api/medical-records/notes/{id}` → **200**
`id` = {noteId}
```json
{
  "consultationId": 20,
  "doctorId": 101,
  "content": "Updated: blood pressure normal, next control in 1 month."
}
```

### DELETE `/api/medical-records/notes/{id}` → **204**
`id` = {noteId}

---

## 5. Business features

| Endpoint | Fill | Expected |
|---|---|---|
| GET `/api/medical-records/stats` | nothing | 200: totals, `recordsByStatus`, `recordsPerMonth`, `topConditions`, `documentsByType`, `notesPerDoctor`, `averageHistoriesPerRecord` |
| GET `/api/medical-records/export/pdf` | optional `search` = `diabetes`, `status` = `ACTIVE`, `sortBy` = `patientId`, `direction` = `asc` | 200 + **Download file** → PDF of the filtered list |
| GET `/api/medical-records/export/excel` | same filters | 200 + **Download file** → `.xlsx` |
| GET `/api/medical-records/{id}/export/pdf` | `id` = `1` | full report of one record (history, documents, notes) |

Tip: create a record and then call `/stats` again; `totalRecords` goes up by 1.

---

## 6. Chatbot (`chatbot-controller`)

### POST `/api/medical-records/chatbot` → **200**
```json
{ "message": "Which patients have diabetes in their history?", "history": [] }
```
The response has `reply` (text) and `toolsUsed` (e.g. `["search_history_by_condition"]`), which proves it read the database.

Other messages to try:
- `"Give me a summary of record 4"`
- `"List the documents of patient 1"`
- `"How many records are active? Give me the statistics"`
- `"What notes did doctor 101 write?"`

Follow-up question (conversation memory):
```json
{
  "message": "And which of them also have hypertension?",
  "history": [
    { "role": "user", "content": "Which patients have diabetes in their history?" },
    { "role": "assistant", "content": "Patients 1 and 6 have type 2 diabetes." }
  ]
}
```
Error test: `{ "message": "" }` → **400**.

---

## 7. Async check (RabbitMQ, optional)

With RabbitMQ running (`docker compose up -d rabbitmq` in `MediLink/docker`), each POST above publishes an event (`medical-record.created`, `medical-document.uploaded`, `medical-note.added`, `medical-record.status-changed`). Watch them in http://localhost:15672 (guest/guest) → **Exchanges → medilink.events** (message rate graph), or follow section 6 of `RUN-AND-TEST.md` to see the messages in a test queue.

---

## Status codes cheat sheet

| Code | Meaning |
|---|---|
| 200 | OK (GET / PUT / PATCH) |
| 201 | Created (POST) |
| 204 | Deleted (DELETE, empty body) |
| 400 | Validation error: the body lists which field is wrong |
| 404 | Id not found |
| 502/503 | A remote service or Groq is unavailable |
