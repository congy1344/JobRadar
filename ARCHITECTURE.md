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
- **API**: jobs search, auth, saved jobs, CV upload, match.
- **Matching**: embed JD at ingest, embed CV at upload, rank by cosine distance in pgvector, then call the LLM only for the top N to explain gaps.

### Frontend (`frontend/`, Next.js + TypeScript)
Talks to the backend over REST only. No direct DB access.

### MCP server (`mcp-server/`, TypeScript)
Thin wrapper over the REST API. Configured by `JOBRADAR_API_URL`. No business logic of its own.

## Data model (initial)

| Table        | Key columns |
|--------------|-------------|
| `job`        | id, source, url (unique), title, company, level, salary_min, salary_max, district, lat, lng, skills[], description, embedding vector, posted_at, crawled_at |
| `app_user`   | id, email, password_hash |
| `saved_job`  | user_id, job_id |
| `cv`         | id, user_id, text, embedding vector, uploaded_at |

## Decisions
- **pgvector over a separate vector DB**: one database to run and back up; data volume is small.
- **LLM only on top-N matches**: embeddings rank cheaply, LLM cost stays bounded.
- **Geocode at ingest, cached**: Nominatim allows ~1 req/s; never geocode on request.
