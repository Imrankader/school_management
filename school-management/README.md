# School Management System

A **modular monolith** built with Spring Boot: one runnable application made of six independent business modules
(auth, student, academic, attendance, fee, notification) for managing school operations: students, academics,
attendance, fees and parent notifications.

> It used to be eight Spring Boot microservices (Eureka registry, API gateway and six services). They were merged
> into a single JVM to cut hosting cost (about 2.3 GB of RAM across 8 JVMs became about 330 MB for one) while
> keeping every API, database and the security behaviour unchanged. See
> [`docs/modular-monolith-migration-plan.md`](../docs/modular-monolith-migration-plan.md) for the reasoning and
> [Differences from the microservice version](#differences-from-the-microservice-version) for what changed.

---

## Architecture Overview

```
                    REACT FRONTEND  (Vercel / localhost:5173)
                               |  HTTP  (Authorization: Bearer <jwt>)
                               v
 +----------------------------------------------------------------------------+
 |  school-app  (one Spring Boot JAR, port 8080)                              |
 |  security perimeter: JWT check on every request, default deny, CORS, gzip  |
 |                                                                            |
 |   auth     student    academic    attendance     fee     notification      |
 |   module   module     module      module         module  module            |
 |     |         |          |            |            |          |            |
 |     |<--- in-process calls through interfaces in school-common ----------->|
 +-----|---------|----------|------------|------------|----------|------------+
       v         v          v            v            v          v
   sms_auth_db  sms_student_db  sms_academic_db  sms_attendance_db  sms_fee_db  sms_notification_db
                              (6 PostgreSQL databases, one per module)
```

Each module keeps its **own database, entities, repositories and transaction manager**; modules never import each
other. The only cross-module calls go through three small interfaces in `school-common`
(`com.school.common.module`): `StudentModuleApi`, `AcademicModuleApi`, `NotificationModuleApi`.

---

## Modules

| Module (Maven)         | Package                   | URL prefix              | Database (default name) | Description                                  |
|------------------------|---------------------------|-------------------------|-------------------------|----------------------------------------------|
| `school-common`        | `com.school.common`       | -                       | -                       | Shared DTOs/enums/exceptions + module APIs   |
| `auth-service`         | `com.school.auth`         | `/api/auth/**`          | `sms_auth_db`           | Users, JWT login, schools, audit log         |
| `student-service`      | `com.school.student`      | `/api/students/**`      | `sms_student_db`        | Student directory, import/export, parents   |
| `academic-service`     | `com.school.academic`     | `/api/academic/**`      | `sms_academic_db`       | Classes, subjects, exams, marks, schedule    |
| `attendance-service`   | `com.school.attendance`   | `/api/attendance/**`    | `sms_attendance_db`     | Attendance, leave, holidays                  |
| `fee-service`          | `com.school.fee`          | `/api/fees/**`          | `sms_fee_db`            | Fee collection & payments                    |
| `notification-service` | `com.school.notification` | `/api/notifications/**` | `sms_notification_db`   | Notifications                                |
| **`school-app`**       | `com.school`              | -                       | -                       | **The only runnable**: wires everything up   |

The `*-service` modules are plain library JARs (no `main`). `school-app` owns what used to be the gateway and the
infrastructure: the 6 `DataSource` / `EntityManagerFactory` / `TransactionManager` stacks
(`com.school.app.persistence`), the security perimeter and CORS (`com.school.app.security`, `com.school.app.web`)
and `application.yml`.

### How modules call each other

| Caller                    | Callee       | Interface (school-common)                  | Used for                                   |
|---------------------------|--------------|--------------------------------------------|--------------------------------------------|
| auth                      | student      | `StudentModuleApi.verifyParentCredentials` | Parent login                               |
| academic, attendance, fee | student      | `StudentModuleApi` (classes, students)     | Class lists / student lookups              |
| student                   | academic     | `AcademicModuleApi.deleteMarksForStudent`  | Clean up marks when a student is deleted   |
| attendance                | notification | `NotificationModuleApi.create`             | Notification when a leave is submitted     |

Results are plain `Map` / `List` structures in exactly the JSON shape the old REST endpoints returned, so each
module's existing mapping code and "log and fall back" behaviour is unchanged.

---

## Security model (read this before changing anything under `school-app/.../security`)

* **One chain, default deny** (`PerimeterSecurityConfig`): every request needs a valid JWT, except
  `POST /api/auth/login`, `POST /api/auth/parent-login`, `POST /api/auth/register`, CORS preflight and
  `GET /actuator/health` / `/actuator/info`. A missing, malformed, tampered or expired token gives **401**; a valid
  token without the required role (rules for `/api/auth/**`) gives **403**.
* **The controllers do their own authorization** from the `Authorization` header (role checks, parent-child
  isolation, school scoping). A request with **no** `Authorization` header is treated as a trusted in-process
  "internal" call and may supply `schoolId` itself. That is only safe because nothing can reach a controller over
  HTTP without a valid token. Cross-module calls are now plain Java calls, never HTTP. Do not add a public path
  without checking the controller behind it.
* `GET /actuator/health` shows component details (all six databases) only to `SUPER_ADMIN`.

---

## Technology Stack

- **Java 17** (builds and runs on 17+) and **Spring Boot 3.3.4**
- **Spring Data JPA / Hibernate 6** + **PostgreSQL** (six databases)
- **Spring Security 6** + **JWT (JJWT 0.11.5)**
- **Lombok**, Bean Validation, Spring Boot Actuator, Apache POI (Excel import/export)
- **Maven** (multi-module). No Spring Cloud: Eureka and the gateway are gone.

---

## Prerequisites

- JDK 17+ and Maven 3.9+
- PostgreSQL 15+ (or the `postgres:16-alpine` Docker image)

---

## Database Setup

Create the 6 databases (names are the defaults; each can be changed with its `*_DB_URL` variable):

```sql
CREATE DATABASE sms_auth_db;
CREATE DATABASE sms_student_db;
CREATE DATABASE sms_academic_db;
CREATE DATABASE sms_attendance_db;
CREATE DATABASE sms_fee_db;
CREATE DATABASE sms_notification_db;
```

**The application never changes a schema by itself**: `spring.jpa.hibernate.ddl-auto` defaults to `validate`
(it used to be `update`), so the schema must already match the entities and startup fails if it does not.
Only for a brand-new, **empty, throw-away local** database set `SPRING_JPA_HIBERNATE_DDL_AUTO=update` once to
create the tables. Never do that against a database that holds real data.

The startup runners (school-id backfills, constraint repairs, bootstrap admin) are unchanged and still run on
every start, each against its own module's database.

---

## Configuration (environment variables)

| Variable                                     | Required | Default / meaning                                                  |
|----------------------------------------------|----------|--------------------------------------------------------------------|
| `DB_PASSWORD`                                | yes      | Password for all six databases                                     |
| `JWT_SECRET`                                 | yes      | HS256 signing secret (>= 32 bytes)                                 |
| `DB_USERNAME`                                | no       | `postgres`                                                         |
| `AUTH_DB_URL`, `STUDENT_DB_URL`, `ACADEMIC_DB_URL`, `ATTENDANCE_DB_URL`, `FEE_DB_URL`, `NOTIFICATION_DB_URL` | no | `jdbc:postgresql://localhost:5432/sms_<module>_db` |
| `CORS_ALLOWED_ORIGINS`                       | no       | Comma-separated production frontend origins (localhost always allowed) |
| `SERVER_PORT`                                | no       | `8080`                                                             |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | no       | `10` per module database (applies to all six pools)                |
| `SPRING_JPA_HIBERNATE_DDL_AUTO`              | no       | `validate`                                                         |
| `BOOTSTRAP_ADMIN_*`, `BOOTSTRAP_SUPERADMIN_*`, `DEFAULT_SCHOOL_NAME` | no | Same as before (first admin / super admin / default school) |

These are the same names the microservices used, so an existing `.env` keeps working.

---

## How to Run

```bash
cd school-management
mvn clean package -DskipTests                       # builds every module and school-app

# set DB_PASSWORD and JWT_SECRET first, then:
java -jar school-app/target/school-app-1.0.0-SNAPSHOT.jar
```

The API address the frontend uses is unchanged: **http://localhost:8080**.
On Windows, `start_all.ps1` at the repository root builds and starts the backend and the React frontend together.

### Docker

```bash
docker build -t school-management .                 # or: docker compose up --build  (app + Caddy HTTPS)
```

`deploy/huggingface/Dockerfile` is the single-container variant (port from `PORT`, default 7860) used for the live
host. It runs one JVM with `-Xmx320m`; the old `-Xmx112m` setting was sized for eight JVMs and must not be reused.

### Tests

```bash
mvn test        # unit tests per module + the Spring Boot tests in school-app (full context, all 6 databases)
```

The Spring Boot tests in `school-app` write to the databases they are pointed at: point the `*_DB_URL`
variables at a **local copy**, never at real data.

---

## Health Checks

```
GET http://localhost:8080/actuator/health        -> {"status":"UP"}   (details for SUPER_ADMIN only)
```

---

## API Reference

All requests go to the application on **port 8080** and need `Authorization: Bearer <jwt>` unless marked public.

### Auth module (`/api/auth`)

| Method | Endpoint               | Description          | Auth Required |
|--------|------------------------|----------------------|---------------|
| POST   | `/api/auth/register`   | Register new user    | No            |
| POST   | `/api/auth/login`      | Login & get JWT      | No            |

**Register body:**
```json
{
  "name": "John Doe",
  "email": "john@school.com",
  "password": "secret123",
  "role": "ADMIN"
}
```

**Login response:**
```json
{
  "token": "eyJhbGc...",
  "type": "Bearer",
  "userId": 1,
  "name": "John Doe",
  "email": "john@school.com",
  "role": "ADMIN"
}
```

---

### Student module (`/api/students`)

| Method | Endpoint              | Description         |
|--------|-----------------------|---------------------|
| GET    | `/api/students`       | Get all students    |
| GET    | `/api/students/{id}`  | Get student by ID   |
| POST   | `/api/students`       | Create student      |
| PUT    | `/api/students/{id}`  | Update student      |
| DELETE | `/api/students/{id}`  | Delete student      |

---

### Academic module (`/api/academic`)

| Method | Endpoint                            | Description            |
|--------|-------------------------------------|------------------------|
| GET    | `/api/academic/classes`             | List all classes       |
| POST   | `/api/academic/classes`             | Create class           |
| GET    | `/api/academic/subjects`            | List all subjects      |
| GET    | `/api/academic/subjects/class/{id}` | Subjects by class      |
| POST   | `/api/academic/subjects`            | Create subject         |
| GET    | `/api/academic/exams`               | List all exams         |
| POST   | `/api/academic/exams`               | Create exam            |
| GET    | `/api/academic/marks/student/{id}`  | Marks by student       |
| POST   | `/api/academic/marks`               | Record mark            |

---

### Attendance module (`/api/attendance`)

| Method | Endpoint                              | Description              |
|--------|---------------------------------------|--------------------------|
| POST   | `/api/attendance`                     | Mark attendance          |
| GET    | `/api/attendance/student/{studentId}` | All records for student  |
| GET    | `/api/attendance/today/{studentId}`   | Today's attendance       |

---

### Fee module (`/api/fees`)

| Method | Endpoint                       | Description           |
|--------|--------------------------------|-----------------------|
| GET    | `/api/fees/student/{studentId}`| Get fees for student  |
| POST   | `/api/fees`                    | Create fee record     |
| PUT    | `/api/fees/{id}`               | Update fee / payment  |

---

### Notification module (`/api/notifications`)

| Method | Endpoint                             | Description              |
|--------|--------------------------------------|--------------------------|
| POST   | `/api/notifications`                 | Send notification        |
| GET    | `/api/notifications/parent/{parentId}`| Get parent notifications|
| PUT    | `/api/notifications/{id}/read`       | Mark as read             |

---

## User Roles

| Role    | Description                          |
|---------|--------------------------------------|
| ADMIN   | Full access to all system operations |
| TEACHER | Manage academics, attendance, marks  |
| PARENT  | View student info and notifications  |

---

## Project Structure

```
school-management/
├── pom.xml                     <- parent POM (module list, dependency management)
├── Dockerfile  docker-compose.yml  Caddyfile
├── school-common/              <- shared library + module API interfaces (com.school.common.module)
├── auth-service/               <- auth module (library JAR)
├── student-service/            <- student module (library JAR)
├── academic-service/           <- academic module (library JAR)
├── attendance-service/         <- attendance module (library JAR)
├── fee-service/                <- fee module (library JAR)
├── notification-service/       <- notification module (library JAR)
└── school-app/                 <- THE runnable application
    └── src/main/java/com/school/
        ├── SchoolApplication.java                 (@SpringBootApplication)
        └── app/
            ├── persistence/   <- per-module DataSource + EntityManagerFactory + TransactionManager
            ├── security/      <- PerimeterSecurityConfig (JWT, default deny, role rules for /api/auth/**)
            └── web/           <- CORS, open-session-in-view for the six EntityManagerFactories
```

Within a module, `@Transactional` always names its module's transaction manager
(`@Transactional(transactionManager = "feeTransactionManager")`), `DataSource` injections are qualified
(`@Qualifier("feeDataSource")`), and its `GlobalExceptionHandler` is scoped to its own package. **There is
intentionally no `@Primary` DataSource / EntityManagerFactory / TransactionManager**: forgetting to name the module
fails loudly instead of silently using another module's database.

---

## Differences from the microservice version

* One process and one port (8080). Eureka, Spring Cloud Gateway, service ports 8081-8086 and 8761 no longer exist.
* `ddl-auto` is `validate` by default (was `update`).
* Public auth paths are POST-only, and only `/actuator/health` + `/actuator/info` are public (was: any method on the
  three auth paths, and all of `/actuator/**` on the auth service). Health details are for `SUPER_ADMIN` only.
* Unknown routes and wrong HTTP methods now return their normal **404 / 405**; the old per-service catch-all handler
  turned some of them into a 500 (for example `GET /api/fees` returned 500, now 405).
* No more 10 s gateway response timeout.
* A request with more than one `Authorization` header is rejected with 400 (it used to defeat the parents' ownership checks).
* Attendance: a PARENT may read only their own child's attendance, the school-wide attendance lists are staff-only, and marking attendance is ADMIN/TEACHER only (previously any logged-in role could read or write).
* JVM sizing: one JVM needs more heap than each of the eight old ones, but far less in total.

## Rollback

Nothing here changes the previous deployment. The microservice version is the code on `main` / `production` and its
already-built image; rolling back is running that previous image again, exactly as before.

---

## Common Response Format

All endpoints return a consistent `ApiResponse<T>` wrapper:

```json
{
  "success": true,
  "message": "Operation completed successfully",
  "data": { ... },
  "timestamp": "2024-01-15T10:30:00"
}
```

Error responses follow `ErrorResponse`:

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Student not found with id: '99'",
  "path": "/api/students/99",
  "timestamp": "2024-01-15T10:30:00"
}
```

---

*Built with Spring Boot 3.3*
