# QueueFlow — Product & Delivery Plan

QueueFlow coordinates a customer's **whole service journey** across several departments, not just one counter.
A journey (e.g. *Outpatient Visit*: Registration → Consultation → Lab ∥ Radiology → Billing → Pharmacy) is a
dependency graph. The engine opens the next stages as soon as their prerequisites finish. It issues a token for
each stage and assigns it to the least-loaded open counter.

Runs entirely on the local machine: React (Vite dev server) + Spring Boot (embedded Tomcat) + MySQL. No Docker, no cloud.

---

## 1. Roles

| Role | Who | Can do |
|---|---|---|
| **ADMIN** | Operations manager | Everything: master data (departments, services, counters, workflows), staff accounts, monitoring, analytics, audit log, plus all staff actions |
| **STAFF** | Counter operator / receptionist | Operate a counter in their department (open/pause/close, call next, serve, complete, transfer, refer), register walk-in customers, look up journeys |
| **CUSTOMER** | Patient / client / citizen | Self-register, start a service journey, track it live, get notifications, cancel, view history |
| *Public* | Lobby TV screen | Read-only **display board** of "now serving" tokens (no login) |

## 2. Core domain model

```
Department ─┬─< ServiceOffering (avg service time, target wait/SLA)
            ├─< Counter (OPEN / PAUSED / CLOSED, operator, services it can serve)
            └─< User (STAFF belongs to a department)

ServiceWorkflow ─< WorkflowStep (service, order) ─< prerequisite steps   ← template DAG

Journey (ref QF-20261124-0007, customer, workflow, priority, status)
   └─< JourneyStage (service, department, token LAB-012, counter, status, timestamps)
          └─< prerequisite stages                                            ← instance DAG
DailyTokenSequence · Notification · AuditLog
```

**Stage lifecycle**

```
LOCKED ──(all prerequisites done)──> WAITING ──call──> CALLED ──start──> IN_SERVICE ──> COMPLETED
                                       ^  │               │  └─recall (count++)            
                                       │  │               └──> NO_SHOW ──requeue──┘
                                       │  └──transfer (keeps place in line)
                                  SKIPPED / CANCELLED
```
The journey becomes **COMPLETED** when every stage is COMPLETED or SKIPPED. Unfinished journeys from earlier days
are auto-**EXPIRED** by a nightly job.

## 3. The "intelligent" part — orchestration engine rules

1. **Dependency resolution.** Each journey copies its workflow's DAG. When a stage completes, every LOCKED stage
   whose prerequisites are all COMPLETED or SKIPPED is activated. Several stages can run in parallel, e.g. Lab and Radiology.
2. **Token issuing.** Each stage gets a per-department, per-day sequence (`LAB-001`, `LAB-002`, …). The sequence is
   issued under a DB row lock, so tokens are never duplicated.
3. **Load-based counter allocation.** On activation, the ticket is assigned to the OPEN counter (that supports
   the service) with the lowest *expected workload* = Σ expected minutes of its waiting + active tickets.
   Ties go to the counter that has served fewer customers today. With no open counter, the ticket waits in the
   department pool.
4. **Rebalancing.** When a counter is paused or closed, its waiting tickets are redistributed with the same rule.
   When a counter opens, unassigned pool tickets are distributed.
5. **Smart "Call next".** Priority first (EMERGENCY > PRIORITY > NORMAL), then longest wait. The counter's own queue
   and the unassigned pool are checked first. If both are empty, it **takes work from busier counters**. A
   customer who is currently CALLED or IN_SERVICE elsewhere is skipped but **keeps their place in line**.
6. **ETA.** Position in queue × the department's rolling average service time from the last 7 days (falling back to the
   configured service time) ÷ effective counters.
7. **Dynamic referrals.** Staff can add a stage during service (a doctor orders an X-ray). It becomes a new node that
   depends on the current stage.
8. **Transfers & no-shows.** A transfer moves a ticket to another counter without losing its original queue time. A
   no-show can be requeued at the back of the line.

## 4. Feature list by module

**Identity & access**: customer self-registration, JWT login, role-based routes/APIs, profile & password change, admin-managed
staff accounts, activate/deactivate users, admin password reset.

**Administration**: CRUD + activate/deactivate for departments (code, location, hours), services (avg time, SLA target),
counters (supported services), and workflows. The visual workflow builder covers steps and prerequisites, with cycle detection.

**Customer portal**: start a journey from the service catalog (preview of steps), live journey tracker (stepper with each
stage's token, counter, position, ETA), "where to go next" banner, notifications, cancel, history.

**Staff console**: pick & open a counter, call next / recall / start / complete (with notes) / skip / no-show / requeue /
transfer / refer to another service, live queue for the counter & department, walk-in registration with priority,
journey lookup by reference.

**Real-time**: WebSocket (STOMP) push. Queue changes refresh every screen, and personal notifications go to the customer
("Token LAB-012 — please proceed to Counter 2, Laboratory, Floor 1").

**Public display board**: full-screen "Now serving" per department plus the next tokens, updated live.

**Monitoring & analytics**: live operations overview (queue length, open counters, longest wait per department),
KPIs (journeys today, completion rate, avg wait, avg service time, SLA breach %), hourly arrivals chart, department and
counter performance tables, staff throughput, CSV export, audit log viewer.

**Platform / non-functional**: layered architecture (controller → service → repository), DTOs, bean validation,
uniform error format, Flyway migrations, pessimistic locking on queue operations, audit trail, OpenAPI/Swagger UI,
Actuator health, CORS, BCrypt, scheduled jobs, seed demo data, unit + integration tests.

## 5. Technology

| Layer | Choice |
|---|---|
| Frontend | React 18 + TypeScript, Vite, Ant Design 5, TanStack Query, React Router, Recharts, STOMP.js |
| Backend | Java 25, Spring Boot 4.2 (Web MVC, Data JPA, Security + OAuth2 Resource Server for JWT, Validation, WebSocket, Actuator), springdoc |
| Database | MySQL 8 (schema via Flyway). An `h2` profile (MySQL mode, in-memory) exists for quick runs and tests |
| API | REST, JSON, `/api/v1/**`; WebSocket `/ws` |

## 6. Delivery phases

| Phase | Scope | Done when |
|---|---|---|
| **1. Foundation** | Project setup, config & profiles, full DB schema, entities, JWT security, auth APIs, error handling, audit, seed data; React shell, login/register, role-based layout & routing | Users of each role can log in and land on their own area |
| **2. Administration** | Departments, services, counters, workflows (DAG builder + validation), user/staff management — APIs + admin screens | Admin can model a full hospital / bank |
| **3. Orchestration engine** | Journey creation, dependency activation, token issuing, load-based allocation, ETA; customer portal & tracker | Customer starts a journey and sees their first token |
| **4. Staff operations** | Counter console, call-next with priority/stealing, full stage lifecycle, transfer, referral, rebalancing, walk-ins | A journey can be driven end-to-end by staff |
| **5. Real-time** | WebSocket push, notifications, public display board | Screens update without refresh |
| **6. Analytics** | Dashboard KPIs, charts, performance tables, CSV export, audit viewer, nightly expiry job | Admin can monitor operations |
| **7. Hardening** | Tests, Swagger, README & run scripts | `run` scripts start everything locally, tests green |

## 7. Running locally (summary — see README)

1. MySQL 8 running locally; DB `queueflow` is auto-created (credentials via `DB_USERNAME` / `DB_PASSWORD`).
2. `backend\mvnw.cmd spring-boot:run` → http://localhost:8080 (Swagger at `/swagger-ui.html`).
3. `cd frontend && npm install && npm run dev` → http://localhost:5173.
