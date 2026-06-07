# CloudDrive

CloudDrive is a Spring Boot 3 backend for a Google Drive-style storage platform. It supports JWT authentication, file upload/download, folder management, versioning, sharing, Redis caching, PostgreSQL metadata, S3 object storage, Elasticsearch search, Actuator monitoring, Flyway migrations, Docker Compose, unit tests, and Testcontainers integration tests.

## Architecture

```text
clients
  -> REST controllers
  -> service interfaces and implementations
  -> repositories / storage clients / cache / search
  -> PostgreSQL, Redis, AWS S3, Elasticsearch
```

Key design choices:

- PostgreSQL is the source of truth for users, folders, file metadata, versions, shares, refresh tokens, and resumable upload sessions.
- S3 stores file bytes. Metadata stores object keys and SHA-256 hashes.
- Redis caches hot file/folder metadata, short-lived frequently downloaded file content, and refresh-token session hints.
- Elasticsearch indexes searchable metadata for low-latency file discovery.
- JWT access tokens are stateless; refresh tokens are rotated and persisted.
- Deletes are soft by default; permanent delete removes metadata and deletes S3 objects only when the object key has no remaining metadata references.

## Project Structure

```text
src/main/java/com/clouddrive
  config        Spring, Security, Redis, S3, OpenAPI configuration
  controller    REST APIs
  domain        JPA entities and enums
  dto           Request/response DTOs
  exception     Global API error handling
  mapper        Entity-to-DTO mapping
  repository    JPA and Elasticsearch repositories
  search        Elasticsearch documents
  security      JWT filter, user principal, user details service
  service       Service interfaces and shared services
  service/impl  Business logic implementations
  storage       S3 storage abstraction
src/main/resources/db/migration
  V1__init_schema.sql
src/test/java
  Mockito unit tests and Testcontainers integration tests
```

## Requirements

- JDK 17+
- Maven 3.9+
- Docker and Docker Compose
- AWS credentials with access to the configured S3 bucket

## Configuration

Copy `.env.example` to `.env` and set:

```bash
AWS_REGION=us-east-1
AWS_S3_BUCKET=your-s3-bucket
AWS_ACCESS_KEY_ID=replace-me
AWS_SECRET_ACCESS_KEY=replace-me
AWS_SESSION_TOKEN=
JWT_SECRET=base64-encoded-256-bit-secret
```

The default local service URLs are defined in `src/main/resources/application.yml`.

## Run With Docker Compose

```bash
docker compose up --build
```

Services:

- API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- PostgreSQL: `localhost:5432`
- Redis: `localhost:6379`
- Elasticsearch: `http://localhost:9200`
- Health: `http://localhost:8080/actuator/health`
- Metrics: `http://localhost:8080/actuator/metrics`

## Run Locally

Start PostgreSQL, Redis, and Elasticsearch, then run:

```bash
mvn spring-boot:run
```

Run unit tests:

```bash
mvn test
```

Run integration tests:

```bash
mvn verify
```

The integration test suite uses Testcontainers and is skipped automatically when Docker is unavailable.

## Core APIs

Authentication:

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/auth/refresh`

Files:

- `POST /api/files/upload`
- `GET /api/files/{id}`
- `GET /api/files/{id}/download`
- `DELETE /api/files/{id}`
- `POST /api/files/{id}/restore`
- `DELETE /api/files/{id}/permanent`
- `PUT /api/files/{id}/rename`
- `PUT /api/files/{id}/move`
- `GET /api/files/search`
- `POST /api/files/{id}/versions`
- `GET /api/files/{id}/versions`
- `POST /api/files/{id}/versions/{versionNumber}/restore`

Resumable uploads:

- `POST /api/files/uploads/resumable`
- `PUT /api/files/uploads/{uploadSessionId}/parts/{partNumber}`
- `GET /api/files/uploads/{uploadSessionId}/progress`
- `POST /api/files/uploads/{uploadSessionId}/complete`
- `DELETE /api/files/uploads/{uploadSessionId}`

Resumable upload initiation requires a 64-character SHA-256 checksum. On completion, CloudDrive hashes the completed S3 object and rejects the upload if the checksum does not match.

Folders:

- `POST /api/folders`
- `GET /api/folders/{id}`
- `PUT /api/folders/{id}`
- `DELETE /api/folders/{id}`

Sharing:

- `POST /api/share`
- `GET /api/share/{token}`
- `GET /api/share/{token}/download`

## Example Flow

Register:

```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"dev@example.com","password":"correct-password"}'
```

Upload:

```bash
curl -X POST http://localhost:8080/api/files/upload \
  -H "Authorization: Bearer <access-token>" \
  -F "file=@README.md"
```

Search:

```bash
curl "http://localhost:8080/api/files/search?q=readme&page=0&size=20" \
  -H "Authorization: Bearer <access-token>"
```

Create public link:

```bash
curl -X POST http://localhost:8080/api/share \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{"fileId":"<file-id>","permission":"READ_ONLY","publicLink":true}'
```

## Production Notes

- Put S3 behind VPC endpoints or private networking where possible.
- Use KMS-encrypted buckets and enforce least-privilege IAM.
- Move Elasticsearch indexing to an outbox/event pipeline for high write volume.
- Store refresh-token metadata in Redis and PostgreSQL as implemented here; use Redis TTL for fast expiry and PostgreSQL for auditability.
- Add rate limits on auth, uploads, public share links, and download APIs.
- Use S3 pre-signed URLs for very high-throughput direct-to-object-store upload/download paths.
- Consider storing upload part sizes if exact progress across re-uploaded chunks is required.
- Use object-reference counting or a dedicated blob table before deleting deduplicated S3 objects at very large scale.
- Public file metadata responses intentionally do not expose internal S3 object keys.

## Interview Discussion Points

- Metadata/object split: PostgreSQL provides transactional metadata while S3 handles durable byte storage.
- Deduplication: SHA-256 hashes avoid storing identical objects repeatedly.
- Cache strategy: Redis accelerates hot metadata reads, short-lived content downloads, and session checks, while cache invalidation is tied to write operations.
- Search indexing: Elasticsearch supports text search across names, content types, folders, and owners.
- Versioning: every current file state has an immutable version record.
- Consistency tradeoff: file upload is coordinated across S3, PostgreSQL, and Elasticsearch; production systems commonly use outbox/retry workers for cross-system reliability.
- Scale path: direct S3 multipart uploads, async scan/index pipelines, sharded metadata tables, CDN-backed downloads, and audit/event streams.
