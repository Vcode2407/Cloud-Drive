# CloudDrive Startup Fix Report

Date: 2026-06-07

## Final Status

PASS. `mvn spring-boot:run` starts CloudDrive successfully with the `local` profile.

Verified startup markers from `target/spring-boot-run.out.log`:

- `Tomcat started on port 8080 (http) with context path '/'`
- `Started CloudDriveApplication in 24.156 seconds`

Verified HTTP endpoints:

- `GET http://localhost:8080/v3/api-docs` -> HTTP 200
- `GET http://localhost:8080/swagger-ui/index.html` -> HTTP 200
- `GET http://localhost:8080/actuator/health` -> HTTP 200, `{"status":"UP","groups":["liveness","readiness"]}`

Current running process:

- `com.clouddrive.CloudDriveApplication --spring.profiles.active=local`

## Commands Re-Run

- `mvn clean compile` -> PASS
- `mvn test` -> PASS, 6 tests run, 0 failures, 0 errors
- `mvn verify` -> PASS, 6 unit tests pass, 1 Testcontainers integration test skipped because Docker is unavailable on this host
- `mvn spring-boot:run` -> PASS, application remains running on port 8080

## Issues Found And Fixed

### 1. AWS SDK v2 S3 Client Builder Type

Root cause:

- `S3Config` used an invalid nested type, `S3Client.Builder`.
- In AWS SDK v2, `S3Client.builder()` returns `software.amazon.awssdk.services.s3.S3ClientBuilder`.

File modified:

- `src/main/java/com/clouddrive/config/S3Config.java`

Patch summary:

- Imported `S3ClientBuilder`.
- Declared the builder as `S3ClientBuilder builder = S3Client.builder()`.
- Preserved region, endpoint override, and path-style S3 configuration.

### 2. JwtService Could Not Be Constructed By Spring

Deepest startup root cause:

- `java.lang.NoSuchMethodException: com.clouddrive.security.JwtService.<init>()`

Spring wrapper chain:

- `BeanInstantiationException: Failed to instantiate [com.clouddrive.security.JwtService]: No default constructor found`
- `BeanCreationException: Error creating bean with name 'jwtService'`
- `UnsatisfiedDependencyException: Error creating bean with name 'jwtAuthenticationFilter'`

File modified:

- `src/main/java/com/clouddrive/security/JwtService.java`

Patch summary:

- Made `JwtService` a valid `@Service`.
- Replaced ambiguous construction with a single public constructor that injects `CloudDriveProperties`.
- Kept JWT signing configuration centralized in `cloud-drive.security.jwt-secret`.
- Verified `JwtAuthenticationFilter` can inject `JwtService`.

### 3. Local Startup Had No Embedded JDBC Driver

Root cause:

- Local startup needed an embedded database path for `spring-boot:run`, but `org.h2.Driver` was not available on the runtime classpath.

File modified:

- `pom.xml`

Patch summary:

- Added `com.h2database:h2` with runtime scope.
- Configured the Spring Boot Maven plugin to run with the `local` profile by default for `mvn spring-boot:run`.

### 4. PostgreSQL Flyway Migration Was Not H2-Compatible

Root cause:

- The production Flyway migration used PostgreSQL-specific SQL that H2 rejected during local startup.
- The first incompatible type was `TIMESTAMPTZ`.

Files modified:

- `src/main/resources/application-local.yml`
- `src/main/resources/db/migration/h2/V1__init_schema.sql`

Patch summary:

- Added a dedicated local Flyway location: `classpath:db/migration/h2`.
- Added an H2-compatible migration that mirrors the production schema.
- Replaced PostgreSQL-only timestamp syntax with `TIMESTAMP WITH TIME ZONE`.

### 5. H2 Rejected PostgreSQL Expression Index Syntax

Root cause:

- H2 rejected the PostgreSQL-style expression index on `LOWER(email)`.

File modified:

- `src/main/resources/db/migration/h2/V1__init_schema.sql`

Patch summary:

- Replaced the expression index with an H2-compatible unique index on `users.email`.
- Preserved local uniqueness enforcement for registration/login flows.

### 6. Elasticsearch Repository Bean Blocked Local Startup

Root cause:

- Local startup disabled Elasticsearch repositories, but `SearchServiceImpl` still required `FileSearchRepository`.
- That created a Spring bean wiring failure when Elasticsearch was not available locally.

Files modified:

- `src/main/java/com/clouddrive/service/impl/SearchServiceImpl.java`
- `src/main/java/com/clouddrive/service/impl/NoopSearchServiceImpl.java`
- `src/main/resources/application-local.yml`

Patch summary:

- Restricted the production Elasticsearch-backed search implementation to `@Profile("!local")`.
- Added `NoopSearchServiceImpl` under `@Profile("local")`.
- Disabled Elasticsearch health checks and repositories in the local profile.
- This keeps production search behavior intact while allowing local startup without an Elasticsearch server.

### 7. Redis Health And Repository Probing Blocked Standalone Local Startup

Root cause:

- Local `spring-boot:run` should not require a running Redis instance just to boot and expose Swagger.

File modified:

- `src/main/resources/application-local.yml`

Patch summary:

- Set local cache type to `simple`.
- Disabled Redis repository scanning and Redis health checks for the local profile.
- Production Redis configuration remains in `application.yml` and Docker Compose.

## Final Startup Evidence

Startup command:

```text
mvn spring-boot:run
```

Relevant log lines:

```text
The following 1 profile is active: "local"
Successfully applied 1 migration to schema "public", now at version v1
Tomcat started on port 8080 (http) with context path '/'
Started CloudDriveApplication in 24.156 seconds
```

Swagger verification:

```text
GET /v3/api-docs -> 200
GET /swagger-ui/index.html -> 200
```

## Residual Notes

- `mvn verify` passes, but `UserRepositoryIT` is skipped because Docker/Testcontainers cannot find a Docker environment on this machine.
- Startup logs still contain non-fatal warnings about Commons Logging discovery and Spring Data strict repository assignment for the Elasticsearch repository. They do not prevent startup or Swagger availability.
