ALTER TABLE job ADD COLUMN address TEXT;

CREATE TABLE geocode_cache (
    query TEXT PRIMARY KEY,
    lat DOUBLE PRECISION,
    lng DOUBLE PRECISION,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((lat IS NULL) = (lng IS NULL))
);

CREATE FUNCTION distance_km(lat1 float8, lng1 float8, lat2 float8, lng2 float8)
RETURNS float8 LANGUAGE SQL IMMUTABLE STRICT PARALLEL SAFE AS $$
    SELECT 12742 * asin(sqrt(least(1.0,
        sin(radians(lat2 - lat1) / 2) ^ 2 +
        cos(radians(lat1)) * cos(radians(lat2)) * sin(radians(lng2 - lng1) / 2) ^ 2)))
$$;
