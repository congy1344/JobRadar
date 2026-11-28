CREATE EXTENSION IF NOT EXISTS vector;
ALTER TABLE job ADD COLUMN embedding vector(1024);
CREATE INDEX job_embedding_idx ON job USING hnsw (embedding vector_cosine_ops);

CREATE TABLE cv (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES app_user ON DELETE CASCADE,
    filename TEXT NOT NULL,
    text TEXT NOT NULL,
    embedding vector(1024),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE match_explanation (
    user_id BIGINT NOT NULL REFERENCES app_user ON DELETE CASCADE,
    job_id BIGINT NOT NULL REFERENCES job ON DELETE CASCADE,
    cv_id BIGINT NOT NULL REFERENCES cv ON DELETE CASCADE,
    result JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (cv_id, job_id)
);
