# CloudDrive Architecture

CloudDrive is a Spring Boot cloud storage platform using PostgreSQL for durable metadata, Redis for cache/session/rate-limit state, MinIO or AWS S3 for object storage, Elasticsearch for search, RabbitMQ for async events, and Prometheus/Grafana for observability.

## 1. System Architecture Diagram

```mermaid
flowchart TB
    Browser["Web / Mobile Client"]
    API["CloudDrive Spring Boot API"]
    Security["Spring Security + JWT"]
    RateLimit["Redis Rate Limiter"]
    Postgres[("PostgreSQL Metadata DB")]
    Redis[("Redis Cache / Sessions")]
    S3[("AWS S3 / MinIO Object Storage")]
    ES[("Elasticsearch")]
    Rabbit["RabbitMQ Event Broker"]
    Prom["Prometheus"]
    Grafana["Grafana"]

    Browser -->|REST / JWT| API
    Browser -->|Presigned PUT| S3
    API --> Security
    API --> RateLimit
    RateLimit --> Redis
    API -->|metadata transactions| Postgres
    API -->|cache read/write| Redis
    API -->|object read/write| S3
    API -->|sync index for read-after-write| ES
    API -->|publish events| Rabbit
    Rabbit -->|SearchIndexEvent| ES
    Rabbit -->|AuditEvent| API
    Rabbit -->|UploadCompletedEvent| API
    Prom -->|scrape /actuator/prometheus| API
    Grafana -->|query| Prom
```

## 2. Upload Flow Diagram

```mermaid
flowchart TD
    Start["Client uploads multipart file to API"]
    Auth["JWT authentication"]
    Limit["Redis per-user and per-IP rate limit"]
    Validate["Validate file name, size, and content type"]
    Hash["Compute SHA-256 hash"]
    Dedupe{"Existing active file with same hash?"}
    Reuse["Reuse existing S3 key"]
    Store["Write object to S3 / MinIO"]
    Metadata["Insert files row"]
    Version["Insert file_versions row"]
    CacheEvict["Evict file metadata/content cache"]
    Index["Index metadata in Elasticsearch"]
    Events["Publish UploadCompleted, SearchIndex, Audit events"]
    Response["Return FileResponse"]

    Start --> Auth --> Limit --> Validate --> Hash --> Dedupe
    Dedupe -->|Yes| Reuse --> Metadata
    Dedupe -->|No| Store --> Metadata
    Metadata --> Version --> CacheEvict --> Index --> Events --> Response
```

## 3. Presigned Upload Sequence Diagram

```mermaid
sequenceDiagram
    participant C as Client
    participant API as CloudDrive API
    participant DB as PostgreSQL
    participant S3 as S3 / MinIO
    participant R as RabbitMQ
    participant ES as Elasticsearch

    C->>API: POST /api/files/uploads/presigned
    API->>API: Authenticate JWT and rate limit
    API->>API: Validate fileName, size, contentType, checksum
    API->>DB: Create upload_sessions row
    API->>S3: Generate presigned PUT URL
    API-->>C: PresignedUploadResponse
    C->>S3: PUT object with Content-Type header
    S3-->>C: 200 OK
    C->>API: POST /api/files/uploads/presigned/{id}/complete
    API->>S3: HEAD object and verify size
    API->>S3: Stream object and compute SHA-256
    API->>DB: Create files and file_versions rows
    API->>ES: Index metadata synchronously
    API->>R: Publish UploadCompletedEvent
    API->>R: Publish SearchIndexEvent
    API->>R: Publish AuditEvent
    API-->>C: FileResponse
```

## 4. Search Indexing Flow

```mermaid
flowchart LR
    FileMutation["File create / rename / move / restore / delete"]
    SyncIndex["Synchronous SearchService index/remove"]
    Event["Publish SearchIndexEvent"]
    Rabbit["RabbitMQ search.index queue"]
    Listener["SearchIndexEventListener"]
    Load["Load file metadata from PostgreSQL"]
    ES["Elasticsearch file_search index"]

    FileMutation --> SyncIndex --> ES
    FileMutation --> Event --> Rabbit --> Listener
    Listener -->|INDEX| Load --> ES
    Listener -->|DELETE| ES
```

CloudDrive performs synchronous indexing for immediate search visibility and also publishes `SearchIndexEvent` for an async, retryable event pipeline. The event listener is idempotent: indexing the same file multiple times overwrites the same Elasticsearch document ID.

## 5. RabbitMQ Event Flow

```mermaid
flowchart TB
    Publisher["CloudDriveEventPublisher"]
    Exchange["Direct exchange: clouddrive.events"]
    UploadQ["Queue: clouddrive.upload.completed"]
    SearchQ["Queue: clouddrive.search.index"]
    AuditQ["Queue: clouddrive.audit"]
    UploadConsumer["UploadCompletedEventListener"]
    SearchConsumer["SearchIndexEventListener"]
    AuditConsumer["AuditEventListener"]
    AuditLog["Structured AUDIT logger"]
    ES["Elasticsearch"]

    Publisher -->|routing key upload.completed| Exchange
    Publisher -->|routing key search.index| Exchange
    Publisher -->|routing key audit| Exchange
    Exchange --> UploadQ --> UploadConsumer
    Exchange --> SearchQ --> SearchConsumer --> ES
    Exchange --> AuditQ --> AuditConsumer --> AuditLog
```

RabbitMQ queues are durable. Publishing is non-fatal to the request path; broker failures are logged so upload/download availability is not coupled to the event system.

## 6. Deduplication Flow

```mermaid
flowchart TD
    Input["Uploaded object or completed presigned object"]
    Hash["Compute SHA-256"]
    Lookup["Find first active file by hash"]
    Exists{"Match found?"}
    Reuse["Use existing s3_key"]
    DeleteTemp["Delete newly uploaded duplicate object"]
    NewKey["Keep new object key"]
    Metadata["Create or update metadata"]
    Version["Record version row"]

    Input --> Hash --> Lookup --> Exists
    Exists -->|Yes, direct upload| Reuse --> Metadata
    Exists -->|Yes, presigned/resumable| DeleteTemp --> Reuse
    Exists -->|No| NewKey --> Metadata
    Metadata --> Version
```

Deduplication is content-addressed by SHA-256 while preserving user-facing metadata. Multiple file records can point to the same physical S3 key. Permanent delete only removes the object when the deleted file was the last database reference to that key.

## 7. Redis Cache Flow

```mermaid
flowchart TD
    Request["GET file metadata or download"]
    CacheKey["Build cache key userId:fileId"]
    RedisCheck{"Redis cache hit?"}
    ReturnCached["Return cached FileResponse / FileDownload"]
    DBRead["Read metadata from PostgreSQL"]
    S3Read["Read object bytes from S3 / MinIO"]
    CacheWrite["Write Redis cache entry with TTL"]
    Response["Return response"]
    Mutation["Rename / move / delete / restore / upload new version"]
    Evict["Evict fileMetadata and fileContent caches"]

    Request --> CacheKey --> RedisCheck
    RedisCheck -->|Yes| ReturnCached
    RedisCheck -->|No metadata| DBRead --> CacheWrite --> Response
    RedisCheck -->|No content| DBRead --> S3Read --> CacheWrite --> Response
    Mutation --> Evict
```

Cache TTLs are intentionally short for file content and longer for metadata. Mutating operations evict related cache namespaces to prevent stale reads.

## 8. Rate Limiting Flow

```mermaid
flowchart TD
    Request["Incoming HTTP request"]
    Excluded{"Swagger, OpenAPI, health, or Prometheus?"}
    Jwt["JWT filter populates SecurityContext"]
    IpKey["Increment Redis key rate-limit:ip:{ip}:{window}"]
    UserKnown{"Authenticated user?"}
    UserKey["Increment Redis key rate-limit:user:{userId}:{window}"]
    Allowed{"Within configured limits?"}
    Continue["Continue filter chain"]
    Reject["Return 429 Too Many Requests"]

    Request --> Excluded
    Excluded -->|Yes| Continue
    Excluded -->|No| Jwt --> IpKey --> UserKnown
    UserKnown -->|Yes| UserKey --> Allowed
    UserKnown -->|No| Allowed
    Allowed -->|Yes| Continue
    Allowed -->|No| Reject
```

The limiter uses Redis fixed windows with separate capacities and windows for users and IPs. If Redis is unavailable, requests are allowed and a warning is logged.

## 9. Database Schema Diagram

```mermaid
erDiagram
    USERS {
        uuid id PK
        varchar email UK
        varchar password
        varchar role
        timestamptz created_at
        timestamptz updated_at
    }

    FOLDERS {
        uuid id PK
        varchar name
        uuid owner_id FK
        uuid parent_folder_id FK
        boolean deleted
        timestamptz deleted_at
        timestamptz created_at
        timestamptz updated_at
    }

    FILES {
        uuid id PK
        varchar name
        uuid owner_id FK
        uuid folder_id FK
        varchar s3_key
        bigint file_size
        varchar hash
        varchar content_type
        varchar upload_status
        int version
        boolean deleted
        timestamptz deleted_at
        timestamptz created_at
        timestamptz updated_at
    }

    FILE_VERSIONS {
        uuid id PK
        uuid file_id FK
        int version_number
        varchar s3_key
        bigint file_size
        varchar hash
        varchar content_type
        timestamptz created_at
        timestamptz updated_at
    }

    SHARES {
        uuid id PK
        uuid file_id FK
        uuid shared_by_user_id FK
        uuid shared_with_user_id FK
        varchar permission
        varchar token UK
        boolean public_link
        timestamptz expiry_date
        timestamptz created_at
        timestamptz updated_at
    }

    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        varchar token UK
        timestamptz expires_at
        boolean revoked
        timestamptz created_at
        timestamptz updated_at
    }

    UPLOAD_SESSIONS {
        uuid id PK
        uuid owner_id FK
        uuid folder_id FK
        varchar file_name
        varchar content_type
        bigint total_size
        bigint uploaded_bytes
        varchar s3_key
        varchar s3_upload_id
        varchar checksum_sha256
        varchar status
        timestamptz created_at
        timestamptz updated_at
    }

    UPLOAD_SESSION_PARTS {
        uuid upload_session_id FK
        int part_number
        varchar etag
    }

    USERS ||--o{ FOLDERS : owns
    FOLDERS ||--o{ FOLDERS : contains
    USERS ||--o{ FILES : owns
    FOLDERS ||--o{ FILES : contains
    FILES ||--o{ FILE_VERSIONS : versions
    FILES ||--o{ SHARES : shared
    USERS ||--o{ SHARES : shared_by
    USERS ||--o{ SHARES : shared_with
    USERS ||--o{ REFRESH_TOKENS : sessions
    USERS ||--o{ UPLOAD_SESSIONS : starts
    FOLDERS ||--o{ UPLOAD_SESSIONS : target
    UPLOAD_SESSIONS ||--o{ UPLOAD_SESSION_PARTS : parts
```

Important indexes:

- `users`: unique lower-case email index.
- `files`: owner/folder active-file index, hash index for deduplication, S3 key index for reference counting.
- `file_versions`: unique `(file_id, version_number)`.
- `shares`: token index and shared-with-user index.
- `upload_sessions`: owner and status indexes.

## 10. Scaling Strategy for 1M Users

### API Layer

- Run CloudDrive API as stateless containers behind a load balancer.
- Keep JWT access tokens self-contained and short-lived.
- Store refresh tokens in PostgreSQL and/or Redis with rotation and revocation.
- Scale horizontally by CPU, request latency, and queue publish latency.
- Use separate autoscaling policies for upload-heavy and metadata/search-heavy workloads if the API is split later.

### Object Storage

- Keep binary data out of the application tier by preferring presigned uploads and downloads.
- Use S3 multipart uploads for large files and browser resumability.
- Store objects under partition-friendly keys such as `users/{ownerId}/{date}/{uuid}-{fileName}`.
- Use lifecycle policies for abandoned multipart uploads and deleted object cleanup.
- Consider S3 Transfer Acceleration or regional buckets for globally distributed users.

### PostgreSQL

- Use PostgreSQL primary plus read replicas for metadata-heavy reads.
- Keep writes on the primary for files, folders, shares, refresh tokens, and upload sessions.
- Partition very large tables by owner hash or creation month once row counts become operationally painful.
- Keep critical indexes small and selective:
  - active files by owner/folder
  - file hash for dedupe
  - share token
  - refresh token active lookup
- Move audit history to an append-only log store if audit volume grows beyond transactional metadata needs.

### Redis

- Use Redis Cluster or managed Redis with replicas for cache/session/rate-limit workloads.
- Separate logical key prefixes and TTLs:
  - `fileMetadata`
  - `fileContent`
  - `sessions`
  - `rate-limit`
- Keep file-content cache limited to small/frequently accessed objects; do not cache large files in Redis.
- Monitor `keyspace_hits`, `keyspace_misses`, memory usage, eviction rate, and command latency.

### Elasticsearch

- Use owner ID as a filter in every query.
- Shard by expected document volume, not user count alone.
- Prefer async indexing through RabbitMQ for bulk updates and rebuilds.
- Maintain a reindex job that can rebuild the search index from PostgreSQL.
- Use index aliases for zero-downtime index migrations.

### RabbitMQ

- Keep upload, search-index, and audit queues separate to isolate backpressure.
- Add dead-letter exchanges for poison messages.
- Use idempotent consumers:
  - Search indexing overwrites by document ID.
  - Audit events are append-only.
  - Upload completed consumers should tolerate duplicates.
- Scale consumers independently based on queue depth and processing latency.

### Rate Limiting and Abuse Protection

- Keep per-IP limits stricter for anonymous endpoints like login/register.
- Keep per-user limits tuned by plan or role if product tiers are added.
- Add endpoint-specific limits for expensive endpoints:
  - upload initiation
  - search
  - share-link creation
  - refresh-token rotation
- Add WAF/CDN edge throttling before traffic reaches the API.

### Observability

- Track API p50/p95/p99 latency by endpoint.
- Track upload latency by mode: direct, presigned, resumable, version.
- Track search latency and Elasticsearch error rate.
- Track Redis cache hit ratio and rate-limit rejection count.
- Track RabbitMQ queue depth, publish failures, and consumer lag.
- Alert on S3 error rates, PostgreSQL connection saturation, and JVM memory pressure.

### Reliability Targets

- API nodes should be stateless and replaceable.
- PostgreSQL requires automated backups, point-in-time recovery, and migration discipline.
- Object storage durability comes from S3/MinIO replication and lifecycle policy.
- Search can be rebuilt from PostgreSQL and object metadata.
- RabbitMQ event loss should be minimized with durable queues and publisher confirms if stricter guarantees are required.

### Capacity Starting Point

For 1M registered users with a smaller daily active subset:

- 6 to 12 API pods to start, autoscaled by CPU and p95 latency.
- PostgreSQL primary with at least one read replica.
- Redis managed cluster with memory sized for hot metadata, sessions, and rate-limit keys.
- Elasticsearch 3-node cluster with replicas for search availability.
- RabbitMQ 3-node quorum-capable cluster for production event durability.
- S3 or distributed MinIO with lifecycle cleanup and multipart upload expiration.

The most important scaling decision is to keep object bytes off the API path through presigned uploads. PostgreSQL should own metadata consistency, S3/MinIO should own bytes, Redis should own transient acceleration and throttling, Elasticsearch should own search, and RabbitMQ should decouple side effects from request latency.
