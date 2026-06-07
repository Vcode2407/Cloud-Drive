# CloudDrive Working Proof

Date: 2026-06-07

## Final Status

CloudDrive is genuinely working for the local end-to-end profile.

- `mvn clean compile` -> PASS
- `mvn test` -> PASS, 6 tests run, 0 failures
- `mvn verify` -> PASS, 6 unit tests pass, 1 Testcontainers integration test skipped because Docker is not installed
- `mvn spring-boot:run` -> PASS
- Running process: `com.clouddrive.CloudDriveApplication --spring.profiles.active=local`

Startup evidence from `target/e2e-spring-boot-run.out.log`:

```text
Successfully applied 1 migration to schema "public", now at version v1
Tomcat started on port 8080 (http) with context path '/'
Started CloudDriveApplication in 19.894 seconds
```

No post-fix server errors were found in the clean E2E run log for:

- `ERROR`
- `Unhandled request failure`
- `Unable to connect to Redis`
- `Unable to cache`

## Swagger, OpenAPI, And Actuator

Swagger UI:

- URL: `http://localhost:8080/swagger-ui/index.html`
- HTTP status: 200
- Controllers visible: `auth-controller`, `file-controller`, `folder-controller`, `share-controller`
- Schemas visible: yes
- Rendered operation blocks detected: 27
- Browser console warnings/errors: none detected

OpenAPI:

- URL: `http://localhost:8080/v3/api-docs`
- HTTP status: 200
- API title: `CloudDrive API`
- Paths loaded: 23
- Schemas loaded: 19
- JSON parsed successfully: yes

Actuator:

- URL: `http://localhost:8080/actuator/health`
- HTTP status: 200
- Body: `{"status":"UP","groups":["liveness","readiness"]}`

## API Flow Results

The final functional proof was saved to `target/e2e-api-results.json`.

| Flow | Result | Evidence |
| --- | --- | --- |
| Register user | PASS | User id `882ae4f2-ec46-4313-b371-247cabd2f14e` |
| Login | PASS | Bearer token returned |
| Refresh token | PASS | New Bearer token returned |
| Create folder | PASS | Folder id `4d83672d-e0c7-4134-87e0-bd726309189b` |
| Get folder | PASS | Returned created folder |
| Rename folder | PASS | Name changed to `E2E Folder Renamed` |
| Upload file | PASS | File id `45b5fd20-29c8-4c5c-9d54-c3372a33220e`, size 38 bytes |
| File-folder relationship | PASS | Uploaded file `folderId` matched created folder id |
| Get file metadata | PASS | Version `1`, `deleted=false` |
| Download file | PASS | 38 bytes, content matched upload |
| Rename file | PASS | Name changed to `e2e-renamed.txt` |
| File versions | PASS | Version history count `1`, first version `1` |
| Create public share link | PASS | Public read-only token length 64 |
| Access shared file | PASS | Shared metadata returned renamed file |
| Download shared file | PASS | 38 bytes, content matched upload |
| Search uploaded file | PASS | Search returned `e2e-renamed.txt` |
| Delete file | PASS | DELETE returned success |
| Delete folder | PASS | DELETE returned success |

## Database Verification

Verified through live API behavior against the running application database:

- User record existed because register/login/refresh completed.
- Folder record existed because create/get/rename/delete completed with the same folder id.
- File record existed because upload/get/rename/delete completed with the same file id.
- File-to-folder relationship was verified by the uploaded file response: `relationshipMatches=true`.
- Versioning data existed because `/api/files/{id}/versions` returned count `1` with version number `1`.
- Share record existed because the generated public share token resolved to the uploaded file and allowed download.

The local profile uses H2 in memory. Direct SQL inspection of the live H2 process was not exposed by the application, so database proof is API-observed rather than shell-query-observed.

## Storage, Cache, And Search Verification

Storage:

- Local profile now uses `LocalStorageService`.
- Upload stored object bytes successfully.
- Owner download returned exactly the uploaded content.
- Public share download returned exactly the uploaded content.
- Actual AWS S3 was not exercised because no AWS credentials/bucket were available in this environment.

Cache:

- Local profile now uses Spring's simple cache and does not attempt Redis for cache reads.
- Refresh-token Redis session caching is skipped under the local profile.
- Actual Redis was not exercised because `localhost:6379` was unreachable and Docker is not installed.

Search:

- Local profile now uses metadata-backed search.
- Searching for `e2e-renamed` returned the uploaded file.
- Actual Elasticsearch indexing was not exercised because `localhost:9200` was unreachable and Docker is not installed.

External services:

```text
Docker: unavailable
PostgreSQL localhost:5432 reachable=false
Redis localhost:6379 reachable=false
Elasticsearch localhost:9200 reachable=false
```

## Screenshots

Generated screenshots:

- `target/proof-screenshots/swagger-desktop.png`
- `target/proof-screenshots/swagger-mobile.png`
- `target/proof-screenshots/openapi-json.png`
- `target/proof-screenshots/actuator-health.png`

## Files Modified During This Verification

- `src/main/java/com/clouddrive/config/CacheConfig.java`
- `src/main/java/com/clouddrive/service/RefreshTokenService.java`
- `src/main/java/com/clouddrive/service/impl/NoopSearchServiceImpl.java`
- `src/main/java/com/clouddrive/storage/S3StorageService.java`
- `src/main/java/com/clouddrive/storage/LocalStorageService.java`

## Issues Found And Fixed

1. Redis cache manager was active under `local`.
   - Root cause: custom `RedisCacheManager` bean ignored `spring.cache.type=simple`.
   - Fix: scoped `CacheConfig` to `@Profile("!local")`.

2. File upload required real S3 under `local`.
   - Root cause: `S3StorageService` was the only `StorageService`.
   - Fix: scoped S3 storage to `@Profile("!local")` and added `LocalStorageService` for `local`.

3. Search returned empty results under `local`.
   - Root cause: local no-op search did not query metadata.
   - Fix: local search now filters `FileMetadataRepository` by owner, name, type, folder name, and owner email.

4. Refresh-token session caching logged Redis connection stack traces under `local`.
   - Root cause: `RefreshTokenService` used `StringRedisTemplate` even when Redis was not available locally.
   - Fix: skip Redis session-cache writes/evictions when the `local` profile is active.

## Failed Or Blocked Checks

- Actual AWS S3 object existence: blocked by missing AWS credentials/bucket in this environment.
- Actual Redis cache entries/hits: blocked because Redis is not running and Docker is unavailable.
- Actual Elasticsearch index/search: blocked because Elasticsearch is not running and Docker is unavailable.
- Actual PostgreSQL row inspection: blocked because PostgreSQL is not running and Docker is unavailable.

The Docker Compose configuration remains the path for full external-service verification on a machine with Docker and AWS-compatible S3 credentials.

## Production Readiness Score

Score: 78/100.

The application now proves its core API behavior locally, including auth, metadata persistence, file storage, downloads, sharing, search, version history, OpenAPI, and Actuator health. The score is not higher because this environment could not verify real PostgreSQL, Redis, Elasticsearch, or AWS S3 integrations end to end.
