# JobRadar VN

[![CI](https://github.com/congy1344/JobRadar/actions/workflows/ci.yml/badge.svg)](https://github.com/congy1344/JobRadar/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![Next.js 16](https://img.shields.io/badge/Next.js-16-000000?logo=nextdotjs&logoColor=white)
![PostgreSQL pgvector](https://img.shields.io/badge/PostgreSQL-pgvector-4169E1?logo=postgresql&logoColor=white)
![MCP SDK](https://img.shields.io/badge/MCP_SDK-TypeScript-3178C6?logo=typescript&logoColor=white)

Full-stack Vietnamese IT job aggregator, semantic CV matcher, and TypeScript MCP server for internships, fresher, and junior roles built with **Java 21 / Spring Boot 3.5**, **Next.js 16**, and **PostgreSQL + `pgvector`**.  
Aggregates schema.org `JobPosting` data across 5 Vietnamese job boards, ranks uploaded PDF CVs inside PostgreSQL using `pgvector` HNSW cosine similarity, provides cached Vietnamese LLM coaching with automatic fallback, and exposes search/matching tools over stdio via MCP.

**Live Demo:** https://job-radar-three-olive.vercel.app/ *(Render Free backend sleeps after 15 min idle — first visit may take 30–60s to wake up with automatic retry.)*

[Architecture](#architecture-overview) | [Tech Stack](#tech-stack) | [UI Preview](#ui-preview) | [Features](#key-features) | [MCP Server](#mcp-server) | [Quick Start](#quick-start)

---

## Architecture Overview

```mermaid
flowchart LR
  Boards["5 Vietnamese IT Job Boards\n(TopDev, CareerViet, TopCV, CareerLink, ViecLam24h)"] -->|"Scheduled Jsoup Crawlers\n(JSON-LD JobPosting + Geocoding)"| API["Spring Boot 3.5 API\n(Search, Auth, CV Upload, Matching)"]
  API <-->|"1,024-dim HNSW Cosine\n& Relational Filters"| PG["PostgreSQL + pgvector\n(Flyway V1–V5)"]
  API <-->|"Embeddings & Gap Coaching\n(503 Auto-Fallback)"| AI["Voyage / Gemini / Claude"]
  Next["Next.js 16 App Router\n(TypeScript)"] -->|"REST JSON & JWT"| API
  MCP["TypeScript MCP Server\n(search_jobs / match_cv)"] -->|"REST JSON / Bearer JWT"| API
  Claude["Claude Desktop / Claude Code"] <-->|"stdio (@modelcontextprotocol/sdk)"| MCP
```

---

## Tech Stack

| Layer | Technologies |
|---|---|
| **Backend** | Java 21, Spring Boot 3.5, Spring Security (HS256 JWT), Spring Data JPA, Flyway (`V1–V5`), Jsoup, Apache PDFBox |
| **Frontend** | Next.js 16 (App Router), React 19, TypeScript 5 |
| **Data & AI** | PostgreSQL + `pgvector` (1,024-dim HNSW cosine index), Voyage / Gemini Embeddings, Claude / Gemini LLM (503 fallback), cached Nominatim geocoding |
| **MCP Server** | TypeScript, `@modelcontextprotocol/sdk`, Zod (stdio transport) |
| **Testing & CI** | JUnit 5, Testcontainers (`pgvector`), Playwright Chromium E2E, Node.js test runner, Docker Compose, GitHub Actions |

---

## Key Features

- **5-Board Job Aggregation:** Scheduled Jsoup crawlers (`TopDev`, `CareerViet`, `TopCV`, `CareerLink`, `ViecLam24h`) extract structured `schema.org` `JobPosting` JSON-LD through one shared parser with polite rate limiting, level filtering (`Intern`, `Fresher`, `Junior`), salary/district normalization, and cached Nominatim geocoding.
- **Multi-Criteria & Radius Search:** Filter openings by keyword, level, district, minimum VND salary, or commuting radius around user coordinates using SQL Haversine distance calculations.
- **Semantic CV Ranking & Gap Coaching:** Upload a PDF CV (extracted via Apache PDFBox) to embed and rank openings via `pgvector` cosine similarity; request structured Vietnamese gap analysis and CV edits powered by Claude/Gemini with automatic `503` fallback and version-checked JSONB caching outside DB transactions.
- **Accounts & Saved Jobs:** Email/password registration and login backed by 7-day JWT auth, persistent saved job lists, and cold-start backend wake-up auto-retry (`WakeUpNotice`).
- **TypeScript MCP Server (`mcp-server/`):** Exposes Zod-validated `search_jobs` and `match_cv` tools over stdio so Claude Desktop or Claude Code can query roles and match CVs directly against the REST API.

---

## UI Preview

| Job Search, Filters & AI CV Match Banner | Bento Job Detail & Metadata |
|---|---|
| ![JobRadar VN Home Search](docs/screenshots/jobradar-home.png) | ![JobRadar VN Job Detail](docs/screenshots/jobradar-detail.png) |

---

## Database Schema & API

Managed with **5 Flyway migrations (`V1–V5`)**, storing relational job data, `pgvector` 1,024-dim embeddings with an HNSW cosine index, geocoding cache, and cached coaching JSONB in a single PostgreSQL instance:

```mermaid
erDiagram
  app_user ||--o| cv : "uploads"
  app_user ||--o{ saved_job : "bookmarks"
  app_user ||--o{ match_explanation : "requests"
  job ||--o{ saved_job : "saved_in"
  job ||--o{ match_explanation : "explained_for"
  cv ||--o{ match_explanation : "evaluated_by"
```

> Full REST API contract (`GET /api/jobs`, `/api/me/cv`, `/api/me/matches`, `/api/me/saved-jobs`), vector pipeline details, and schema definitions: [ARCHITECTURE.md](ARCHITECTURE.md)

---

## MCP Server

Build `mcp-server/` locally and connect it to Claude Code:

```bash
cd mcp-server
npm ci && npm run build
claude mcp add jobradar -- node "$(pwd)/dist/index.js"
```

- `search_jobs` queries the public API (`JOBRADAR_API_URL`, default `http://localhost:8080`).
- `match_cv` authenticates via `JOBRADAR_TOKEN` (Bearer JWT from `POST /api/auth/login`) for ranked matches and coaching explanations.
- Full client configuration for Claude Desktop and Claude Code: [mcp-server/README.md](mcp-server/README.md)

---

## Quick Start

### Option A — Docker Compose

```bash
cp .env.example .env
# Set JWT_SECRET in .env to a random secret (>= 32 UTF-8 bytes); AI keys are optional for search & accounts
docker compose up -d --build
```

- Web App: `http://localhost:3000`
- Backend Health: `http://localhost:8080/actuator/health`

### Option B — Local Development

**Prerequisites:** Docker, JDK 21+, Maven, Node.js 22+

```bash
cp .env.example .env
docker compose up -d db
cd backend && mvn spring-boot:run
```

In a second terminal:

```bash
cd frontend
cp .env.example .env.local
npm ci && npm run dev
```

*(A fresh database starts empty; the scheduled crawler populates listings on its interval unless manually triggered via `CrawlController` or E2E seeding.)*

---

## Verification & Testing

- **Backend (JUnit 5 + Testcontainers `pgvector`):** `cd backend && mvn -B clean test`
- **Frontend (ESLint + Next.js 16 production build):** `cd frontend && npm ci && npm run lint && npm run build`
- **MCP Server (TypeScript build + Node test suite):** `cd mcp-server && npm ci && npm test`
- **Playwright Chromium E2E:**

```bash
docker compose -f docker-compose.yml -f docker-compose.e2e.yml up -d --build --wait
(cd e2e && npm ci && npx playwright install --with-deps chromium && npx playwright test)
docker compose -f docker-compose.yml -f docker-compose.e2e.yml down -v
```

---

## Repository Structure

```text
JobRadar/
├── backend/          # Spring Boot 3.5 REST API, 5-board Jsoup crawlers, Flyway V1–V5, pgvector matching
├── frontend/         # Next.js 16 App Router UI with Haversine near-me search, CV upload, and wake-up notice
├── mcp-server/       # TypeScript stdio MCP server exposing search_jobs and match_cv
├── e2e/              # Playwright Chromium end-to-end tests with deterministic seed overrides
├── docs/             # UI screenshots and project documentation
├── .github/          # GitHub Actions CI workflows (backend, frontend, MCP, Dockerized Playwright E2E)
├── ARCHITECTURE.md   # System design, REST endpoint specifications, and data model
└── docker-compose.yml
```

## License

MIT
