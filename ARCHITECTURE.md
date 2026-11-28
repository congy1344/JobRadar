# Architecture

```
 Job boards ──► Crawlers (Jsoup, @Scheduled) ──► Normalizer ──► PostgreSQL + pgvector
                                                                  ▲        │
                                       Embedding / LLM API ◄──────┤        │
                                                                  │        ▼
 Next.js frontend ───────────── REST ─────────────► Spring Boot API
 MCP server (npm) ─ search_jobs / match_cv ─ REST ─►
        ▲
 Claude / Claude Code
```

## Components

### Backend (`backend/`, Spring Boot 3)
- **Crawler** (`CrawlService`): a source is just data, listing URLs plus a regex for job links. Every job page is read through its schema.org `JobPosting` JSON-LD (`JobPostingParser`), so one parser serves all sources. Runs every 6h, sources one at a time, 3s pause before each request, URLs already in the DB are not refetched. Only intern/fresher/junior jobs are stored (title first, then required months of experience).
  - Sources: TopDev, CareerViet. ITviec was dropped: Cloudflare returns 403 to automated clients and we don't work around bot protection.
- **Normalizer**: salary text → `salary_min`/`salary_max` (VND), title → `level`, address → `district` + lat/lng.
- **API**: public job search and account registration/login. Private endpoints accept a seven-day HS256 Bearer JWT. Set `JWT_SECRET` to a random secret of at least 32 UTF-8 bytes. Browser CORS origin defaults to `http://localhost:3000` (`jobradar.cors.origin`).
- **Matching**: embed JD at ingest, embed CV at upload, rank by cosine distance in pgvector, then call the LLM only for the top N to explain gaps.

### Frontend (`frontend/`, Next.js + TypeScript)
Talks to the backend over REST only. No direct DB access.

### MCP server (`mcp-server/`, TypeScript)
Thin wrapper over the REST API. Configured by `JOBRADAR_API_URL`. No business logic of its own.

## REST endpoints

| Method and path | Behavior |
|---|---|
| GET `/api/jobs` | Paged search by level, district, minSalary and q. Supply lat, lng and radiusKm together for a haversine radius search over geocoded jobs. |
| GET `/api/jobs/{id}` | Public job details. |
| POST `/api/auth/register` | Email and password (at least eight characters, at most 72 UTF-8 bytes). Returns a token, or 409 for an existing email. |
| POST `/api/auth/login` | Email and password. Returns a token, or 401 for invalid credentials. |
| GET `/api/me` | Current user's id and email. |
| GET `/api/me/saved-jobs` | Current user's saved jobs, newest save first. |
| PUT / DELETE `/api/me/saved-jobs/{jobId}` | Save or remove a job idempotently (204). Saving a missing job returns 404. |

## Data model

| Table        | Key columns |
|--------------|-------------|
| `job`        | id, source, url (unique), title, company, level, salary_min, salary_max, address, district, lat, lng, skills[], description, posted_at, crawled_at |
| `app_user`   | id, email (unique, lowercase), password_hash (BCrypt), created_at |
| `saved_job`  | user_id and job_id (composite primary key, cascading foreign keys), saved_at |
| `geocode_cache` | query (primary key), lat, lng, created_at. Null coordinates record a permanent miss for that query. |

## Decisions
- **pgvector over a separate vector DB**: one database to run and back up; data volume is small.
- **LLM only on top-N matches**: embeddings rank cheaply, LLM cost stays bounded.
- **Geocode at ingest, cached**: each new job uses its first listed address, then district and region if the full-address lookup finds nothing. One crawler process serializes requests to Nominatim with a one-second pause. HTTP failures leave the query uncached and the job is saved without coordinates.
