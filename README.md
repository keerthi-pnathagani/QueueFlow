# QueueFlow — Intelligent Multi-Department Service Orchestration

QueueFlow coordinates a customer's **entire service journey** across departments (hospital, bank, government office).
Each service request is a dependency graph of stages. The engine opens the next stages as soon as their prerequisites
finish. It issues a token per stage and routes each ticket to the least-loaded open counter. Customers, staff and
administrators all see live status.

Everything runs **locally**: React (Vite) + Spring Boot + MySQL. No Docker, no cloud.
The full product plan and phase breakdown are in [docs/PLAN.md](docs/PLAN.md).

---

## 1. Prerequisites

| Tool | Version | Check |
|---|---|---|
| Java JDK | 25 or newer | `java -version` |
| Node.js | 20 or newer | `node -v` |

That's all. Maven is not required (the project ships `mvnw.cmd`). MySQL and the mail server are **portable copies
inside the project** (`.tools\`). They are downloaded once by a script, need no admin rights, and install nothing system-wide.

| Local service | Address | Purpose |
|---|---|---|
| MySQL 8.4 | `127.0.0.1:3307`, database `queueflow`, user `queueflow` / `queueflow` | Application database |
| Mailpit | SMTP `127.0.0.1:1026`, inbox **http://localhost:8026** | Catches every email QueueFlow sends |

The ports differ from the usual 3306/1025/8025, so QueueFlow can run next to other local projects.

## 2. Run it

**One time only**, download and set up MySQL and Mailpit (about 290 MB):
```powershell
.\scripts\install-tools.ps1
```

Then open two PowerShell windows in the project folder.

**Backend** (http://localhost:8080). It starts MySQL and Mailpit automatically if they aren't running:
```powershell
.\run-backend.ps1
```
Flyway creates the schema. On an empty database, demo data is loaded: a hospital with 6 departments, 11 services,
14 counters, 7 workflows, staff and customers, plus **7 days of historical visits** so the analytics have data.

**Frontend** (http://localhost:5173):
```powershell
.\run-frontend.ps1
```

Then open **http://localhost:5173**.

| URL | What |
|---|---|
| http://localhost:5173 | Web application |
| http://localhost:5173/display | Public lobby display board (no login, put it on a TV) |
| http://localhost:8026 | Mailpit, the local inbox showing every email sent |
| http://localhost:8080/swagger-ui.html | Interactive API documentation |
| http://localhost:8080/actuator/health | Health check |

Managing the local services:
```powershell
.\scripts\dev-services.ps1 status    # or: start / stop
```

> Quick try without MySQL: `.\run-backend.ps1 -H2` uses an in-memory database (data is lost on stop).

### Demo accounts

| Role | Email | Password |
|---|---|---|
| Admin | `admin@queueflow.local` | `Admin@123` |
| Admin | `ops.manager@queueflow.local` | `Admin@123` |
| Staff — Registration | `anita.sharma@queueflow.local`, `rahul.verma@queueflow.local` | `Staff@123` |
| Staff — Consultation | `meera.iyer@…`, `arjun.rao@…`, `kavya.nair@queueflow.local` | `Staff@123` |
| Staff — Laboratory | `suresh.kumar@…`, `priya.das@queueflow.local` | `Staff@123` |
| Staff — Radiology | `vikram.singh@…`, `neha.kapoor@queueflow.local` | `Staff@123` |
| Staff — Billing | `rohan.mehta@…`, `divya.pillai@queueflow.local` | `Staff@123` |
| Staff — Pharmacy | `farhan.ali@…`, `sneha.reddy@queueflow.local` | `Staff@123` |
| Customer | `customer@queueflow.local` | `Customer@123` |

The login page has one-click buttons that fill in these accounts.

### Emails

Every email goes to **Mailpit at http://localhost:8026**, so nothing reaches real mailboxes during development.

| Email | Sent when | Respects user's opt-out |
|---|---|---|
| Welcome | A customer registers | no (account) |
| Account created | An admin creates a staff/admin/customer account | no (account) |
| Password reset link | *Forgot password?* on the sign-in page (one-time link, 30 min) | no (security) |
| Password changed / reset by admin | The password changes in any way | no (security) |
| Request registered | A journey starts: token, where to go, the full visit plan | yes |
| It's your turn | Staff call the customer: token, counter, location | yes |
| Missed call | Staff mark a no-show; includes how to rejoin | yes |
| Visit complete | All stages are done; includes a summary with times | yes |
| Request cancelled / expired | Cancelled by customer/staff, or not finished by end of day | yes |
| Daily operations report | Every day at 20:00 to all admins (configurable), or on demand | yes |

Walk-in visitors registered without an email are never emailed. Users can turn off notification emails in **My profile**.
Admins see every email under **Configuration -> Email Log**, with delivery status, preview, resend, *Send test email*
and *Send today's report now*.

Delivery uses a **transactional outbox**. The email is stored in the same database transaction as the business change and
sent after commit. If the mail server is down, it retries automatically with backoff (up to 5 attempts), and the user's
action never fails because of email.

To send real emails, point the SMTP settings at a real provider:
```powershell
$env:MAIL_HOST='smtp.office365.com'; $env:MAIL_PORT='587'; $env:MAIL_USERNAME='...'; $env:MAIL_PASSWORD='...'
$env:MAIL_SMTP_AUTH='true'; $env:MAIL_STARTTLS='true'; $env:MAIL_FROM='queueflow@yourdomain.com'
.\run-backend.ps1
```

### Try the end-to-end flow
1. Sign in as **Customer**, choose *New service request* and then *Full Diagnostic Check-up*. You get token `REG-00x`.
2. In another browser (or a private window), sign in as **Anita** (Registration). Open *Registration Desk 1*, then use *Call next*, *Start* and *Complete*.
3. The customer's screen updates live. Consultation is now open with an `OPD-` token. Repeat with Meera (OPD).
4. After the consultation, **Lab and X-Ray open in parallel**. Billing opens only after both are done.
5. Watch `/display` and the admin *Operations dashboard* update in real time.

## 3. Configuration

All settings live in `backend/src/main/resources/application.yml` and can be overridden with environment variables:

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:mysql://127.0.0.1:3307/queueflow?...` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `queueflow` / `queueflow` | MySQL credentials |
| `JWT_SECRET` | dev value | HS256 signing key (≥ 32 chars) — change it outside local dev |
| `JWT_VALIDITY_MINUTES` | `480` | Login session length |
| `SEED_DEMO_DATA` | `true` | Load demo data into an empty database |
| `SERVER_PORT` | `8080` | Backend port |
| `MAIL_HOST` / `MAIL_PORT` | `127.0.0.1` / `1026` | SMTP server (Mailpit locally) |
| `MAIL_USERNAME` / `MAIL_PASSWORD` / `MAIL_SMTP_AUTH` / `MAIL_STARTTLS` | empty / empty / `false` / `false` | SMTP auth for a real provider |
| `MAIL_FROM` / `MAIL_FROM_NAME` | `no-reply@queueflow.local` / `QueueFlow` | Sender |
| `MAIL_ENABLED` | `true` | `false` records emails in the log without sending |
| `APP_URL` | `http://localhost:5173` | Base URL used for links inside emails |
| `MAIL_DAILY_REPORT_CRON` | `0 0 20 * * *` | When the admin daily report is sent |

To start over with fresh demo data, stop the backend and run:
```powershell
"DROP DATABASE queueflow; CREATE DATABASE queueflow;" | .\.tools\mysql\bin\mysql.exe --port=3307 --host=127.0.0.1 -u root
```

## 4. Features

**Customer**: self-registration, service catalog with journey preview, live journey tracker (dependency map, token,
counter, queue position, ETA), a "where to go next" banner, live notifications, cancel, rejoin the queue after a missed call, history.

**Staff**: counter console (open, pause, resume, close; call next or call a specific ticket; recall; start; complete with
notes; no-show; skip; transfer to another counter while keeping the place in line; refer to another service, which adds a new
stage to the journey), walk-in registration with priority, department queue view, journey lookup.

**Admin**: live operations dashboard (load level per department, SLA breaches, queue vs. capacity), analytics with date
range (completion rate, average wait and service, SLA %, daily trend, hourly profile, department/counter/staff/workflow
performance, CSV export). Also: management of departments, services (avg time, wait SLA), counters (service restrictions),
**visual workflow builder** (DAG with cycle detection), users and staff, and an audit log.

**Engine rules** (`backend/src/main/java/com/queueflow/engine`):
- *Dependency resolution*: stages activate when all prerequisites are completed or skipped; independent stages run in parallel.
- *Tokens*: per department, per day (`LAB-001`), issued under a row lock.
- *Load-based allocation*: a ticket goes to the open counter with the least expected work (the sum of expected service
  minutes). Ties go to the counter that has served fewer customers today.
- *Rebalancing*: when a counter opens, pauses or closes, the department's waiting tickets are redistributed.
- *Call next*: priority first (Emergency > Priority > Normal), then longest wait. The counter's own lane and the pool come
  first, then it takes work from busier counters. A customer who is at another counter is skipped but keeps their place.
- *ETA*: queue position × rolling average service time (last 7 days, blended with the configured time).
- *Housekeeping*: journeys left unfinished on a previous day are expired; stale counters are closed (nightly and at startup).

## 5. Architecture

```
frontend/ (React 18 + TypeScript + Vite + Ant Design + TanStack Query + Recharts + STOMP)
   └─ /api/* and /ws proxied to :8080
backend/  (Java 25, Spring Boot 4.2)
   ├─ web/          REST controllers (/api/v1/**), role-based @PreAuthorize
   ├─ service/      application services (auth, users, master data, journeys, analytics, audit, notifications)
   ├─ engine/       orchestration engine, allocation, ETA, queue operations, live read models, housekeeping
   ├─ domain/       JPA entities
   ├─ repository/   Spring Data repositories (incl. pessimistic department lock)
   ├─ realtime/     after-commit WebSocket broadcasting
   ├─ config/       security (JWT resource server), WebSocket, OpenAPI
   └─ resources/db/migration   Flyway SQL (MySQL)
```

- **Security**: stateless JWT (HS256), BCrypt passwords, roles ADMIN, STAFF and CUSTOMER enforced on every endpoint and in services
  (staff can only operate counters of their own department; customers only see their own journeys).
- **Consistency**: every queue mutation in a department runs under a `SELECT … FOR UPDATE` on the department row, so two
  counters can never call the same ticket. Entities that change concurrently use optimistic versioning.
- **Real time**: changes publish events that are pushed over STOMP **after the transaction commits**:
  `/topic/queues` (public refresh signal) and `/user/queue/notifications` (personal, JWT-authenticated).
- **Errors**: one JSON error format, `{ status, code, message, fieldErrors }`.

## 6. Tests

```powershell
cd backend
.\mvnw.cmd test
```
- `WorkflowGraphValidationTest`: DAG validation (cycles, self-dependency, unknown or duplicate steps).
- `AllocationPickTest`: counter selection rules.
- `OrchestrationIntegrationTest`: the real engine on an isolated in-memory DB. It covers parallel stages and journey completion, emergency-first calling,
  load balancing and rebalancing on close, skipping customers busy at another counter, duplicate-request protection,
  the journey emails, never emailing walk-ins, and the full forgot-password flow (one-time link, no account enumeration).

Frontend type check and production build: `cd frontend; npm run build`.
