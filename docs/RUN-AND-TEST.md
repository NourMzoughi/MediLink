# MediLink · MS5 Medical Record: run & test cheat sheet

Run every command in **PowerShell**. Use one window per service and keep it open; press `Ctrl+C` in a window to stop that service.
Open new windows after any install, so PATH is up to date.

## 0. Ports

| Port | What | Owner |
|---|---|---|
| **8086** | medical-record-service | **me (MS5)** |
| 8761 | Eureka | group |
| 8080 | API Gateway | group |
| 4200 | Angular frontend | group |
| 5432 | PostgreSQL (MS5 database) | me |
| 5672 / 15672 | RabbitMQ (optional, async) | group |
| 8084 8085 8087 8088 8090 | teammates' services | don't use |

---

## 1. One-time checks

```powershell
java -version
```
```powershell
mvn -v
```
```powershell
node -v
```

Expected: Java 17, Maven 3.9.x, Node ≥ 18.

Make sure your PostgreSQL password is in
`medical-record-service/src/main/resources/application-local.yml` (git-ignored):

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/medilink_medical_records
    username: postgres
    password: <your postgres password>
groq:
  api-key: <your Groq key>
```

---

## 2. Start the database

PostgreSQL runs as a Windows service. Check that it's running:
```powershell
Get-Service postgresql*
```
If its status is `Stopped`, start it (run PowerShell as administrator):
```powershell
Start-Service postgresql-x64-16
```
The database `medilink_medical_records` is created automatically on the first start of the service.

### (Optional) RabbitMQ, only needed for the async test
With Docker Desktop installed:
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\docker"; docker compose up -d rabbitmq
```
Without RabbitMQ the app still works; the service only logs `Connection refused` warnings for AMQP.

---

## 3. Start the apps, in this order, one window each

**Window 1: Eureka (8761)**
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\eureka-server"; mvn spring-boot:run
```
Wait for `Started EurekaServerApplication`.

**Window 2: medical-record-service (8086)**
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\medical-record-service"; mvn spring-boot:run
```
Wait for `Started MedicalRecordServiceApplication` (and `Fictitious medical records seeded` on the first run).

**Window 3: API Gateway (8080)**
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\api-gateway"; mvn spring-boot:run
```
Wait for `Started ApiGatewayApplication`. The gateway can answer **503 for ~30 s** until Eureka refreshes; that's normal.

**Window 4: Angular frontend (4200)**
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\medical-record-front"; npm.cmd install; npm.cmd start
```
`npm.cmd install` is only needed the first time, or after `package.json` changes. The browser opens http://localhost:4200.

> Use `npm.cmd`, not `npm`: PowerShell script execution is disabled on this PC.

---

## 4. Test in the browser

| Check | URL |
|---|---|
| Services registered (`MEDICAL-RECORD-SERVICE`, `API-GATEWAY`) | http://localhost:8761 |
| Swagger (all endpoints, "Try it out") | http://localhost:8086/swagger-ui.html |
| API through the gateway | http://localhost:8080/api/medical-records |
| Frontend | http://localhost:4200 |

In the frontend:
- **Records:** type in the search box (e.g. `diab`, `asthma`, `2`); results update without a button. Change status/date filters and click column headers to sort. Try **Export PDF** / **Export Excel**.
- **New record / Edit / Delete:** use the buttons; change the status directly from the table.
- **Open a record (eye icon):** the History / Documents / Notes tabs, each with live search, sort, add/edit/delete. Upload a PDF or image in Documents, then download it. **Full record PDF** button.
- **Statistics:** KPI cards and charts.
- **Chatbot (robot, bottom right):** "Which patients have diabetes in their history?", "Summarize medical record #1", "Show the statistics of the module".

---

## 5. Test the API from PowerShell

Set the base URL once in the window. Use `8080` to go through the gateway, or `8086` to call the service directly:
```powershell
$B = "http://localhost:8080/api/medical-records"
```

List / search / sort:
```powershell
Invoke-RestMethod "${B}?search=diab&sortBy=patientId&direction=asc" | ConvertTo-Json -Depth 5
```
Record with all joined data (history, documents, notes, patient info):
```powershell
Invoke-RestMethod "$B/1/details" | ConvertTo-Json -Depth 5
```
Create a record:
```powershell
Invoke-RestMethod "$B" -Method Post -ContentType "application/json" -Body '{"patientId": 8, "status": "ACTIVE"}'
```
Add an antecedent to record 1:
```powershell
Invoke-RestMethod "$B/1/histories" -Method Post -ContentType "application/json" -Body '{"conditionName": "Asthma", "description": "Test", "diagnosedAt": "2024-01-10"}'
```
Add a note to record 1:
```powershell
Invoke-RestMethod "$B/1/notes" -Method Post -ContentType "application/json" -Body '{"doctorId": 101, "content": "Control in 3 months"}'
```
Change the status:
```powershell
Invoke-RestMethod "$B/1/status" -Method Patch -ContentType "application/json" -Body '{"status": "ARCHIVED"}'
```
Validation error (expected 400 with field errors):
```powershell
try { Invoke-RestMethod "$B" -Method Post -ContentType "application/json" -Body '{}' } catch { $_.ErrorDetails.Message }
```
Statistics:
```powershell
Invoke-RestMethod "$B/stats" | ConvertTo-Json -Depth 5
```
Exports (files land in the current folder):
```powershell
Invoke-WebRequest "$B/export/pdf" -OutFile records.pdf; Invoke-WebRequest "$B/export/excel" -OutFile records.xlsx; Invoke-WebRequest "$B/1/export/pdf" -OutFile record-1.pdf
```
Chatbot:
```powershell
Invoke-RestMethod "$B/chatbot" -Method Post -ContentType "application/json" -Body '{"message": "Which patients have diabetes?", "history": []}'
```
Delete a record (replace 8 with an existing id):
```powershell
Invoke-RestMethod "$B/8" -Method Delete
```

---

## 6. Test inter-service communication

**Synchronous (OpenFeign → user-service / appointment-service).**
While teammates' services are offline, `GET $B/1/details` shows `"available": false` for the patient: the circuit breaker fallback is working.
When `user-service` runs (registered in Eureka with `GET /api/users/{id}`), the patient's real name appears.

### Asynchronous (RabbitMQ with Docker Desktop)

How it works: MS5 talks to the other services through the topic exchange **`medilink.events`**.
- **MS5 consumes** `consultation.completed`, which appointment-service sends when a consultation ends. MS5 then auto-creates a note in the patient's record.
- **MS5 publishes** `medical-record.created`, `medical-record.status-changed`, `medical-document.uploaded` and `medical-note.added`.

#### A. Start RabbitMQ
1. Open **Docker Desktop** and wait until it says *Engine running*.
2. In a new PowerShell window:
   ```powershell
   cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\docker"; docker compose up -d rabbitmq
   ```
3. Check that it's up. The first start takes ~20 s.
   ```powershell
   docker ps --filter name=medilink-rabbitmq
   ```
4. Open the UI: http://localhost:15672 (login `guest` / password `guest`).

#### B. (Re)start medical-record-service
If the service was already running before RabbitMQ, restart it (`Ctrl+C`, then `mvn spring-boot:run`) so it connects cleanly.
In the logs, the `Connection refused` AMQP warnings must be gone.

In the RabbitMQ UI you should now see:
- **Exchanges** tab: `medilink.events` (type *topic*)
- **Queues and Streams** tab: `medical-record.consultation-completed`, with **1 consumer** (that's MS5 listening)

#### C. Test MS5 as a CONSUMER (consultation.completed → auto note)

**Option 1: from the RabbitMQ UI**
1. **Exchanges** → `medilink.events` → **Publish message**
2. Routing key: `consultation.completed`
3. Payload:
   ```json
   { "consultationId": 500, "appointmentId": 5, "patientId": 1, "doctorId": 101, "summary": "Consultation done, all good" }
   ```
4. Click **Publish message**. You should see *Message published*.

**Option 2: from PowerShell (RabbitMQ HTTP API)**
```powershell
$auth = @{ Authorization = "Basic " + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("guest:guest")) }; $msg = @{ properties = @{ content_type = "application/json" }; routing_key = "consultation.completed"; payload = '{"consultationId":501,"appointmentId":6,"patientId":2,"doctorId":102,"summary":"Follow-up OK (sent from PowerShell)"}'; payload_encoding = "string" } | ConvertTo-Json -Depth 3; Invoke-RestMethod "http://localhost:15672/api/exchanges/%2F/medilink.events/publish" -Method Post -Headers $auth -ContentType "application/json" -Body $msg
```
Expected answer: `routed : True`.

**Check the result**
- Service logs: `Received consultation.completed ...`, then `Auto-created note for consultation 500 in record 1`
- API:
  ```powershell
  Invoke-RestMethod "${B}/1/notes?search=Auto" | ConvertTo-Json -Depth 5
  ```
- Frontend: open record #1 → **Doctor notes** tab. A note starting with `[Auto]` is there.
- Send a `patientId` that has no record, e.g. `99`: MS5 **creates a new record** for that patient automatically, and it shows up in the Records list.
- Send the same `consultationId` twice: the second message is ignored (`Note already exists for consultation ...`). Duplicates are prevented.

#### D. Test MS5 as a PRODUCER (events published by MS5)
By default no other service listens yet, so create a test queue to catch the events:
1. RabbitMQ UI → **Queues and Streams** → *Add a new queue* → Name: `test-ms5-events` → **Add queue**
2. Open `test-ms5-events` → **Bindings** → *From exchange* `medilink.events`, Routing key `#` (= every event on the exchange) → **Bind**
3. Do something in the app (frontend or PowerShell), for example:
   ```powershell
   Invoke-RestMethod "$B" -Method Post -ContentType "application/json" -Body '{"patientId": 9, "status": "ACTIVE"}'
   ```
   Uploading a document or adding a note also publishes an event.
4. In the queue `test-ms5-events` → **Get messages** → **Get Message(s)**. You see the JSON event, e.g.
   ```json
   {"type":"medical-record.created","recordId":9,"patientId":9,"data":{"status":"ACTIVE"},"occurredAt":"..."}
   ```
   The service logs also print `Event published [medical-record.created] record=9`.

#### E. Resilience demo (async)
Stop RabbitMQ:
```powershell
cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\docker"; docker compose stop rabbitmq
```
Then create or modify records. The REST API still works; MS5 just logs `RabbitMQ unavailable, event [...] not published`. Restart RabbitMQ with `docker compose start rabbitmq`, and MS5 reconnects by itself.

---

## 7. Stop everything

- Press `Ctrl+C` in each window (frontend, gateway, service, Eureka).
- RabbitMQ (if started with Docker):
  ```powershell
  cd "C:\Users\ASUS\Desktop\projet microservice\MediLink\docker"; docker compose stop rabbitmq
  ```
- PostgreSQL can keep running; it's a Windows service.

If a port stays busy after closing a window (e.g. 8086), find and kill the leftover process:
```powershell
Get-NetTCPConnection -State Listen -LocalPort 8086 | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force }
```

---

## 8. Troubleshooting

| Symptom | Fix |
|---|---|
| `docker : Le terme «docker» n'est pas reconnu` / `docker not recognized` | Docker's folder (`%LOCALAPPDATA%\Programs\DockerDesktop\resources\bin`) is now on your user PATH. Close the old PowerShell window and open a new one. |
| `password authentication failed for user "postgres"` | Wrong password in `application-local.yml` |
| `Connection refused` to 5432 | Start the `postgresql-x64-16` Windows service |
| `Port 8086 was already in use` | A previous run is still alive; kill it (see section 7) |
| Gateway returns 503 | Wait ~30 s after the service starts, then check http://localhost:8761 |
| Frontend says "Server unreachable" | The gateway (8080) isn't running |
| `npm.ps1 cannot be loaded` | Use `npm.cmd` |
| Chatbot says "not configured" / "invalid key" | Check `groq.api-key` in `application-local.yml`, then restart the service |
| Chatbot says model error | Available Groq models change; set `groq.model` (currently `openai/gpt-oss-120b`) |
| XAMPP shows "Tomcat" on 8080 | It's actually the gateway (Java). Ignore it; don't press Stop |
