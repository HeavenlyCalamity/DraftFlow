CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS pipeline_runs (
    id UUID PRIMARY KEY,
    topic_prompt TEXT NOT NULL,
    niche VARCHAR(120) NOT NULL,
    aspect_ratio VARCHAR(32) NOT NULL,
    status VARCHAR(40) NOT NULL,
    auto_approve BOOLEAN NOT NULL DEFAULT FALSE,
    research_brief_json TEXT,
    storyboard_json TEXT,
    critic_score INTEGER,
    critic_feedback TEXT,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS stage_executions (
    id UUID PRIMARY KEY,
    pipeline_run_id UUID NOT NULL REFERENCES pipeline_runs(id) ON DELETE CASCADE,
    stage_name VARCHAR(64) NOT NULL,
    attempt INTEGER NOT NULL DEFAULT 1,
    status VARCHAR(32) NOT NULL,
    summary TEXT,
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_stage_executions_run
    ON stage_executions(pipeline_run_id, started_at);

CREATE TABLE IF NOT EXISTS worker_jobs (
    id UUID PRIMARY KEY,
    pipeline_run_id UUID NOT NULL REFERENCES pipeline_runs(id) ON DELETE CASCADE,
    job_type VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL,
    payload_json TEXT NOT NULL,
    output_asset_key VARCHAR(512),
    thumbnail_asset_key VARCHAR(512),
    worker_id VARCHAR(128),
    attempt INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 3,
    error_message TEXT,
    claimed_at TIMESTAMPTZ,
    heartbeat_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_worker_jobs_status_created
    ON worker_jobs(status, created_at);

CREATE TABLE IF NOT EXISTS media_assets (
    id UUID PRIMARY KEY,
    pipeline_run_id UUID NOT NULL REFERENCES pipeline_runs(id) ON DELETE CASCADE,
    asset_type VARCHAR(32) NOT NULL,
    storage_key VARCHAR(512) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT,
    duration_seconds DOUBLE PRECISION,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_media_assets_run
    ON media_assets(pipeline_run_id, created_at DESC);

CREATE TABLE IF NOT EXISTS publish_records (
    id UUID PRIMARY KEY,
    pipeline_run_id UUID NOT NULL REFERENCES pipeline_runs(id) ON DELETE CASCADE,
    platform VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    metadata_json TEXT,
    external_post_id VARCHAR(256),
    external_url VARCHAR(512),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_publish_records_run
    ON publish_records(pipeline_run_id, created_at DESC);
