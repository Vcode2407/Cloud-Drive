CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'))
);

CREATE UNIQUE INDEX ux_users_email ON users (email);

CREATE TABLE folders (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    owner_id UUID NOT NULL REFERENCES users(id),
    parent_folder_id UUID REFERENCES folders(id),
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_folders_owner_parent ON folders(owner_id, parent_folder_id);
CREATE INDEX ix_folders_parent ON folders(parent_folder_id);

CREATE TABLE files (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    owner_id UUID NOT NULL REFERENCES users(id),
    folder_id UUID REFERENCES folders(id),
    s3_key VARCHAR(1024) NOT NULL,
    file_size BIGINT NOT NULL,
    hash VARCHAR(128) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    upload_status VARCHAR(32) NOT NULL,
    version INTEGER NOT NULL,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_files_size CHECK (file_size >= 0),
    CONSTRAINT chk_files_version CHECK (version >= 1),
    CONSTRAINT chk_files_upload_status CHECK (upload_status IN ('INITIATED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'ABORTED'))
);

CREATE INDEX ix_files_owner_folder ON files(owner_id, folder_id);
CREATE INDEX ix_files_hash ON files(hash);
CREATE INDEX ix_files_s3_key ON files(s3_key);

CREATE TABLE file_versions (
    id UUID PRIMARY KEY,
    file_id UUID NOT NULL REFERENCES files(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL,
    s3_key VARCHAR(1024) NOT NULL,
    file_size BIGINT NOT NULL,
    hash VARCHAR(128) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_file_versions_number CHECK (version_number >= 1),
    CONSTRAINT chk_file_versions_size CHECK (file_size >= 0)
);

CREATE UNIQUE INDEX ux_file_versions_file_number ON file_versions(file_id, version_number);

CREATE TABLE shares (
    id UUID PRIMARY KEY,
    file_id UUID NOT NULL REFERENCES files(id) ON DELETE CASCADE,
    shared_by_user_id UUID NOT NULL REFERENCES users(id),
    shared_with_user_id UUID REFERENCES users(id),
    permission VARCHAR(32) NOT NULL,
    token VARCHAR(128) NOT NULL UNIQUE,
    public_link BOOLEAN NOT NULL DEFAULT FALSE,
    expiry_date TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_shares_permission CHECK (permission IN ('READ_ONLY', 'READ_WRITE')),
    CONSTRAINT chk_shares_target CHECK (public_link = TRUE OR shared_with_user_id IS NOT NULL)
);

CREATE INDEX ix_shares_file ON shares(file_id);
CREATE INDEX ix_shares_shared_with ON shares(shared_with_user_id);
CREATE INDEX ix_shares_token ON shares(token);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(160) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX ix_refresh_tokens_token_active ON refresh_tokens(token);

CREATE TABLE upload_sessions (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES users(id),
    folder_id UUID REFERENCES folders(id),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    total_size BIGINT NOT NULL,
    uploaded_bytes BIGINT NOT NULL DEFAULT 0,
    s3_key VARCHAR(1024) NOT NULL,
    s3_upload_id VARCHAR(512) NOT NULL,
    checksum_sha256 VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_upload_sessions_total_size CHECK (total_size > 0),
    CONSTRAINT chk_upload_sessions_uploaded CHECK (uploaded_bytes >= 0),
    CONSTRAINT chk_upload_sessions_status CHECK (status IN ('INITIATED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'ABORTED'))
);

CREATE INDEX ix_upload_sessions_owner ON upload_sessions(owner_id);
CREATE INDEX ix_upload_sessions_status ON upload_sessions(status);

CREATE TABLE upload_session_parts (
    upload_session_id UUID NOT NULL REFERENCES upload_sessions(id) ON DELETE CASCADE,
    part_number INTEGER NOT NULL,
    etag VARCHAR(255) NOT NULL,
    PRIMARY KEY (upload_session_id, part_number),
    CONSTRAINT chk_upload_session_parts_number CHECK (part_number >= 1)
);
