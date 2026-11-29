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
- **Normalizer**: normalizes salary, level and district. New jobs must also have an IT keyword in the title or skills before geocoding, saving or embedding. The crawler remembers rejected URLs until restart.
- **API**: public job search and account registration/login. Private endpoints accept a seven-day HS256 Bearer JWT. Set `JWT_SECRET` to a random secret of at least 32 UTF-8 bytes. Browser CORS origin defaults to `http://localhost:3000` (`jobradar.cors.origin`).
- **Matching**: Voyage embeds job descriptions at ingest and up to 64 outstanding jobs every 30 minutes. Set `EMBEDDING_BACKFILL_CRON=-` to disable the scheduled batch. PDFBox extracts CV text at upload. Voyage embeds the first 16,000 characters as a query and the first 8,000 characters of each job as a document. Both use 1,024 dimensions. PostgreSQL ranks embedded jobs by cosine distance, optionally filtered by level.

### Frontend (`frontend/`, Next.js + TypeScript)
Talks to the backend over REST only. No direct DB access.

### MCP server (`mcp-server/`, TypeScript)
The Node.js stdio process exposes two MCP tools through the v1 SDK. It validates inputs with Zod and uses global fetch against `JOBRADAR_API_URL` (default `http://localhost:8080`).

- `search_jobs` calls public `GET /api/jobs`, converts the salary filter from millions to VND, and reads `content` and `page.totalElements` from Spring's paged response.
- `match_cv` sends `JOBRADAR_TOKEN` as a Bearer JWT to `GET /api/me/matches` for ranked job/score pairs or to `POST /api/me/matches/{jobId}/explain` for coaching. Explanation results link to the public job-detail endpoint.
- Successful tools return readable text and structured JSON. Tool errors provide recovery instructions for authentication, missing CVs and unavailable AI features.

## REST endpoints

| Method and path | Behavior |
|---|---|
| GET `/api/jobs` | Paged search by level, district, minSalary and q. Supply lat, lng and radiusKm together for a haversine radius search over geocoded jobs. |
| GET `/api/jobs/{id}` | Public job details. |
| POST `/api/auth/register` | Email and password (at least eight characters, at most 72 UTF-8 bytes). Returns a token, or 409 for an existing email. |
| POST `/api/auth/login` | Email and password. Returns a token, or 401 for invalid credentials. |
| GET `/api/me` | Current user's id and email. |
| POST `/api/me/cv` | Upload or replace the current CV via multipart field `file`. Accepts PDFs up to 5 MB with at least 200 extracted characters. Returns CV metadata. |
| GET / DELETE `/api/me/cv` | Read filename, upload time and character count, or delete the CV and its explanations. GET returns 404 for a missing CV. |
| GET `/api/me/matches` | Ranked job and rounded cosine similarity percentage. Optional `level` and `limit` (default 20, maximum 50). Returns 404 for a missing CV. |
| POST `/api/me/matches/{jobId}/explain` | Vietnamese coaching feedback for the current CV and selected job. Returns the cached JSON on repeat requests. |
| GET `/api/me/saved-jobs` | Current user's saved jobs, newest save first. |
| PUT / DELETE `/api/me/saved-jobs/{jobId}` | Save or remove a job idempotently (204). Saving a missing job returns 404. |

## Data model

| Table        | Key columns |
|--------------|-------------|
| `job`        | id, source, url (unique), title, company, level, salary_min, salary_max, address, district, lat, lng, skills[], description, posted_at, crawled_at, embedding (HNSW cosine index) |
| `cv` | id, user_id (unique), filename, extracted text, embedding, uploaded_at. Deleting the user removes the CV. |
| `match_explanation` | user_id, cv_id and job_id (composite primary key on cv_id and job_id), result (JSONB), created_at. Foreign keys cascade on delete. |
| `app_user`   | id, email (unique, lowercase), password_hash (BCrypt), created_at |
| `saved_job`  | user_id and job_id (composite primary key, cascading foreign keys), saved_at |
| `geocode_cache` | query (primary key), lat, lng, created_at. Null coordinates record a permanent miss for that query. |

## Decisions
- **pgvector over a separate vector DB**: one database to run and back up; data volume is small.
- **On-demand explanations**: selecting “Giải thích” on a cache miss sends the CV text and job description to Claude outside a database transaction. Before caching the response, the insert checks the CV id and upload timestamp. Replacing a CV clears its explanations. Refusals return 502 and leave the cache empty.
- **Optional providers**: an empty `VOYAGE_API_KEY` disables embedding, CV upload and matching. An empty `ANTHROPIC_API_KEY` disables explanations. Disabled endpoints return 503. Users can still inspect or delete their stored CV.
- **Geocode at ingest, cached**: each new job uses its first listed address, then district and region if the full-address lookup finds nothing. One crawler process serializes requests to Nominatim with a one-second pause. HTTP failures leave the query uncached and the job is saved without coordinates.
