CREATE TABLE job (
    id          BIGSERIAL PRIMARY KEY,
    source      VARCHAR(50)  NOT NULL,
    url         TEXT         NOT NULL UNIQUE,
    title       TEXT         NOT NULL,
    company     TEXT,
    level       VARCHAR(20)  CHECK (level IN ('INTERN', 'FRESHER', 'JUNIOR')),
    salary_min  BIGINT,
    salary_max  BIGINT,
    district    VARCHAR(100),
    lat         DOUBLE PRECISION,
    lng         DOUBLE PRECISION,
    skills      TEXT[]       NOT NULL DEFAULT '{}',
    description TEXT,
    posted_at   TIMESTAMPTZ,
    crawled_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX job_level_idx ON job (level);
CREATE INDEX job_posted_at_idx ON job (posted_at DESC);
