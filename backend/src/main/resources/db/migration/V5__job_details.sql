ALTER TABLE job
    ADD COLUMN employment_type TEXT,
    ADD COLUMN valid_through TIMESTAMPTZ,
    ADD COLUMN experience TEXT,
    ADD COLUMN industry TEXT,
    ADD COLUMN company_logo TEXT,
    ADD COLUMN company_url TEXT,
    ADD COLUMN benefits TEXT;
