# Worker Attendance & Overtime Settlement Engine

This repository contains the completed hiring assignment for the Java Backend Developer role. It implements a daily attendance logging and automated monthly overtime settlement system, and resolves 5 production backend tickets (LF-201 to LF-205).

## Base Repository Selection
> **Which HRMS we forked and why:**
> We forked the suggested `spring-boot-fullstack-professional` repository because it provides a clean, pre-configured Spring Boot + JPA + PostgreSQL template with React frontend integration, allowing us to build the attendance features on top of a stable base.

---

## Technical Stack
* **Java 17** (Temurin OpenJDK)
* **Spring Boot 3.2.5** (upgraded from 2.4.3 for Jakarta EE compatibility)
* **Hibernate / Spring Data JPA**
* **Supabase** (PostgreSQL cloud database)
* **Redis** (Local caching & active workers log)

---

## Setup & Running Instructions

### 1. Database Setup (Supabase)
Create a project on [Supabase](https://supabase.com). Obtain your database connection details.
* **Direct Connection (for local dev)**: `jdbc:postgresql://<db-host>:5432/<db-name>`
* **Connection Pooler (for staging/production)**: `jdbc:postgresql://<db-host>:6543/<db-name>?prepareThreshold=0` (port 6543 uses PgBouncer, preventing connection exhaustion under moderate traffic).

### 2. Redis Setup
Ensure you have a Redis instance running locally on port 6379, or provide a cloud connection string.

### 3. Environment Properties
Update your database and Redis secrets in `src/main/resources/application-dev.yml` (local development) or set environment variables:
* `DB_HOST`: Supabase host
* `DB_NAME`: Database name (usually `postgres`)
* `DB_USER`: Database username
* `DB_PASSWORD`: Database password
* `REDIS_HOST`: Redis host (defaults to `localhost`)
* `REDIS_PORT`: Redis port (defaults to `6379`)

### 4. Build and Run the App
Since Maven wrapper is included, you can compile and boot the backend server:

```bash
# Compile backend code (excluding frontend node install for rapid testing)
.\mvnw.cmd compile -P!build-frontend

# Run the Spring Boot server
.\mvnw.cmd spring-boot:run -P!build-frontend
```

Upon startup, a `DataSeeder` automatically populates the database with 3 workers and 2 sites if it is empty, making instant testing possible.

---

## Design Decisions & Tradeoffs

1. **Schema Strategy**:
   * Entities are strictly defined with database-level constraints (`nullable = false`, unique indices).
   * `@ManyToOne` relationships are configured as `FetchType.LAZY` to avoid accidental eager loading.
   * A unique index is placed on the worker's phone to enforce uniqueness.
   * `OvertimeEntry` tracks month as a string format `YYYY-MM` and has a database index to make monthly queries and settlement aggregations extremely efficient.

2. **Redis Active Workers Cache**:
   * Active workers are stored in Redis under the key pattern `active_worker:{workerId}` with a **16-hour TTL**.
   * If a worker forgets to clock out, the key automatically expires.
   * **DB-Degradation Fallback**: The `GET /active` endpoint reads from Redis. If Redis goes offline, instead of crashing, a try-catch block intercepts the connection exception and falls back to a database JOIN query to fetch active logs.

3. **Lazy Shift Expiry Cleanup**:
   * Besides an hourly cron-based `@Scheduled` job to sweep and close shifts exceeding 16 hours, the system checks for open shifts on subsequent `clock-in` requests. If an open shift older than 16 hours is found, it is closed and flagged lazy-style before creating the new clock-in record.

---

## Part 2: Backend Ticket Resolutions

* **TICKET LF-201 (CORS)**: Configured a security filter chain in `SecurityConfig.java` to process CORS headers first, ensuring preflight `OPTIONS` requests are resolved before security parameters reject them. Origins are externalized in `application.yml`.
* **TICKET LF-202 (Redis Resilience)**: Implemented a custom `CacheErrorHandler` bean in `RedisConfig.java` to capture Redis connection drop exceptions. Manual Redis operations are wrapped in try-catches to automatically fallback to the database. The actuator Redis health indicator has been disabled so it does not flag the app down.
* **TICKET LF-203 (N+1 Query & Pagination)**: Replaced list queries in `AttendanceLogRepository` with `Pageable` parameters and implemented `@EntityGraph(attributePaths = {"worker", "site"})` to fetch the entity and its associations in a single SQL JOIN query.
* **TICKET LF-204 (Overtime Transaction & SMS)**: Wrapped the settlement service in a `@Transactional` block. Used Spring's `ApplicationEventPublisher` to emit an event which is handled by a listener using `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`. This guarantees SMS notifications fire only after a successful database commit.
* **TICKET LF-205 (Staging Connection Drop)**: Tuned HikariCP connection pool parameters (`max-lifetime: 300s`, `keepalive-time: 30s`) in `application-staging.yml` to prevent Supabase from closing idle connections. Relocated the slow 3-second external government API call out of the transactional boundary so it does not hold database connections hostage.

---

## REST API endpoints & `curl` Examples

### 1. Attendance Log - Clock In
Logs worker arrival at site. (Seeds: Worker `1`, Site `1`).
```bash
curl -X POST http://localhost:8080/api/attendance/clock-in \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1, "siteId": 1}'
```

### 2. Attendance Log - Clock Out
Logs worker departure, calculates shift duration, and creates overtime entry if hours > 8.0.
```bash
curl -X POST http://localhost:8080/api/attendance/clock-out \
  -H "Content-Type: application/json" \
  -d '{"workerId": 1}'
```

### 3. Active Workers List
Lists currently clocked-in workers (exclusively served from Redis with DB fallback).
```bash
curl -X GET http://localhost:8080/api/attendance/active
```

### 4. Paginated Attendance Logs
Fetch attendance logs for a worker within a date range (page size defaults to 20).
```bash
curl -X GET "http://localhost:8080/api/attendance/log?workerId=1&from=2026-06-01&to=2026-06-30&page=0&size=5"
```

### 5. Overtime Summary
Gets monthly overtime aggregated logs, including a slow 3-second simulation call to the government minimum wage rate.
```bash
curl -X GET "http://localhost:8080/api/overtime/summary/1?month=2026-06"
```

### 6. Overtime Monthly Settlement
Atomically settles all pending overtime logs for a past completed month. (Returns 400 if trying to settle the current active month).
```bash
curl -X POST "http://localhost:8080/api/overtime/settle/1?month=2026-05"
```

---

## AI Tools Used
* **Gemini 3.5 Flash / Claude 3.5 Sonnet (via Antigravity)**: Used for architecture planning, schema modeling, transaction management code, HikariCP pool optimization, and writing detailed README/documentation.
