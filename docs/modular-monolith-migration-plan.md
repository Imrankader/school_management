# Modular monolith migration plan

Branch: `feature/modular-monolith` (cut from `main` @ `9cbfa58`, which is the code running in production).
Production, its database and its deployment are **not** touched by anything on this branch.

## 1. What exists today

| Module | Port | DB | Notes |
|---|---|---|---|
| service-registry | 8761 | – | Eureka server |
| api-gateway | 8080 | – | JWT check (signature + expiry) on every `/api/**` except 3 public auth paths; CORS; gzip; routes `/api/<x>/**` to a service |
| auth-service | 8081 | sms_auth_db | Only module with Spring Security (role rules for `/api/auth/**`) |
| student-service | 8082 | sms_student_db | |
| academic-service | 8083 | sms_academic_db | |
| attendance-service | 8084 | sms_attendance_db | |
| fee-service | 8085 | sms_fee_db | |
| notification-service | 8086 | sms_notification_db | |

Findings that drive the design:

1. **Authorization lives in the controllers**, via a per-module `JwtDecoder` reading the `Authorization` header.
   A request with **no** `Authorization` header is treated as a trusted internal service-to-service call
   (it may supply `schoolId` itself). The only thing stopping the outside world from using that branch is the
   gateway rejecting every `/api/**` request without a valid token. The monolith must keep that perimeter
   exactly, and must default-deny.
2. Services never import each other. The only coupling is 6 HTTP clients (`*ServiceClient`) that go through
   Eureka (`lb://`) with a `localhost:<port>` fallback:
   auth→student (parent login), student→academic (delete marks), attendance→notification, and
   academic/attendance/fee→student (read student lists).
3. 12 startup `CommandLineRunner`s run DDL/DML (backfills, constraint repairs, bootstrap admins) on **their own** DB through an injected `DataSource`.
4. 6 × `GlobalExceptionHandler`, 5 × `JwtDecoder`, 5 × `SchoolIdBackfillRunner`, 4 × `StudentServiceClient` share simple class names (bean-name collisions).
5. 22 `@Transactional` sites (auth 5, student 2, academic 12, fee 3) and 9 `DataSource` / 1 `EntityManager` injection points.

## 2. Target architecture

```
school-management/
  school-common/          shared kernel + module APIs (interfaces only)
  auth-service/  student-service/  academic-service/
  attendance-service/  fee-service/  notification-service/     -> plain library jars, no main class
  school-app/             the only runnable: @SpringBootApplication, 6 datasources, security, CORS, application.yml
```

* Each service stays its own Maven module and package (`com.school.<module>`), so module boundaries are still
  enforced by the compiler (no module depends on another module).
* Cross-module calls go through interfaces in `school-common` (`com.school.common.module.*`), implemented by the
  owning module. This also avoids a Maven cycle (student <-> academic).
* The interface contract is the **same JSON shape** the REST endpoints returned (`Map`/`List`), so each client's
  existing mapping code and error/fallback behaviour is reused unchanged; only the transport changes (HTTP -> method call).
* Eureka and Spring Cloud (gateway, loadbalancer, discovery) are removed. `service-registry` and `api-gateway` modules are deleted from this branch (still intact on `main`).

## 3. Key decisions and why

| Topic | Decision |
|---|---|
| Databases | 6 `DataSource` + `EntityManagerFactory` + `TransactionManager`, same env vars (`AUTH_DB_URL`, `STUDENT_DB_URL`, `ACADEMIC_DB_URL`, `ATTENDANCE_DB_URL`, `FEE_DB_URL`, `NOTIFICATION_DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) and same defaults. Hikari still bound from `spring.datasource.hikari.*`, so `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` keeps working for every pool. |
| No `@Primary` datasource | Deliberate fail-fast: any unqualified `DataSource` / `EntityManager` / `@Transactional` that I missed fails at startup or first call instead of silently running a runner's DDL against the wrong database. |
| Transactions | Each `@Transactional` names its module's transaction manager; each repository set is bound to its module's EMF + TM. |
| Naming strategy | Hibernate properties come from Boot's own `JpaProperties`/`HibernateProperties`, so column naming is identical to today (`validate` would otherwise fail). |
| Schema | `spring.jpa.hibernate.ddl-auto` defaults to **`validate`** (was `update`). Overridable by env (`SPRING_JPA_HIBERNATE_DDL_AUTO`). The startup runners are unchanged and still run (they were already part of production behaviour). |
| Security | One Spring Security chain. Default deny: everything needs a valid JWT except `POST /api/auth/{login,parent-login,register}`, CORS preflight and `/actuator/health`+`/info`. Missing/invalid token -> **401** (as the gateway did); wrong role on `/api/auth/**` -> **403** (as the auth module did). The existing role rules for `/api/auth/**` are copied verbatim. Internal calls are now Java calls, so the "no header = internal" branch is unreachable from HTTP. |
| Open-session-in-view | Was on (Boot default) in every service; registered for all 6 EMFs so lazy loading in controllers/serialization behaves as before. |
| Bean names | `FullyQualifiedAnnotationBeanNameGenerator` for component scan (no source edits, no collisions). `GlobalExceptionHandler`s are scoped with `basePackages` so each module keeps its own error responses. |
| Port / env | Listens on `server.port` 8080 (the gateway's port) and honours `SERVER_PORT` exactly as `start.sh` does today. |
| Actuator | `health,info`; health details only for authorised callers (the gateway used to hide DB state; the monolith owns DBs now). |

## 4. Staged implementation (each stage must compile / pass before the next)

1. **Build skeleton** – parent pom (drop Spring Cloud), strip Eureka + boot-repackage from service poms, add `school-app`, delete the 8 `*Application` classes.
2. **Persistence** – 6 datasource/JPA configs, qualify runners and `@PersistenceContext`, name the TM on every `@Transactional`.
3. **Web perimeter** – security chain, CORS (same origin rules), gzip, OSIV, scoped exception handlers.
4. **Module APIs** – replace the 6 HTTP clients by direct calls through the `school-common` interfaces.
5. **Build + start locally** against *copies* of the local databases; confirm the 6 DB connections, runners, and startup/memory numbers.
6. **Regression** – existing unit + SpringBoot tests (run in the monolith context), `e2e/local_workflow_e2e.py`, and an old-vs-new response diff of read endpoints; auth/authorization matrix (no token, bad token, each role).
7. **Docs** – README architecture/module/config/run instructions, then commit on this branch only.

## 5. Explicitly out of scope until approved

Push, merge to `main`, anything under production (EC2, Neon, Vercel, DuckDNS), staging/production deployment,
JVM-heap retuning of the live container (the current `-Xmx112m` was sized for 8 JVMs and is wrong for one JVM), and
any change to the frontend.

## 6. Rollback

Production keeps running the current image (`school-railway:9cbfa58`) and `main`/`production` are untouched.
Nothing on this branch changes that; rolling back later is "run the previous image tag" as already documented.
