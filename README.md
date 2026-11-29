# JobRadar VN

Aggregates IT intern/fresher job posts in Vietnam, filters them by distance, and uses AI to match your CV against each job description.

> Status: in development. See [ROADMAP.md](ROADMAP.md).

<!-- TODO week 4: demo GIF here -->
<!-- CI badge placeholder: add the ci.yml workflow badge here. -->

## Features

- **Job aggregation**: scheduled crawlers (Jsoup) for TopDev and CareerViet, reading schema.org `JobPosting` data, with rate limiting and normalization (salary, level, district).
- **Filters**: stack, level, salary, and distance from your location (OpenStreetMap geocoding).
- **Accounts**: sign in and save jobs.
- **CV matching**: upload a PDF CV; embeddings (pgvector) score it against each JD, and an LLM explains missing skills and suggests CV edits.
- **MCP server**: Search jobs, rank them against an uploaded CV and request coaching from Claude Desktop or Claude Code.

## Tech stack

| Layer    | Tech |
|----------|------|
| Backend  | Java 21, Spring Boot 3, PostgreSQL + pgvector, Jsoup |
| Frontend | Next.js, TypeScript |
| AI       | Embeddings + LLM (CV–JD explanation) |
| MCP      | TypeScript, `@modelcontextprotocol/sdk` |
| Quality  | JUnit 5, Testcontainers, Playwright, GitHub Actions, Docker Compose |

## Repository layout

```
backend/     Spring Boot API + crawlers
frontend/    Next.js app
mcp-server/  MCP server (npm package)
```

## Getting started

### Run everything in Docker

From the repository root, run `cp .env.example .env`. Set `JWT_SECRET` in that file to a random secret of at least 32 UTF-8 bytes. Docker Compose reads the root `.env` automatically. Leave the AI keys empty to use search, accounts and saved jobs on their own.

```sh
docker compose up -d --build
```

Open http://localhost:3000. Check API health at http://localhost:8080/actuator/health. If local PostgreSQL uses port 5432, set `DB_PORT=5433` in `.env`. Use `FRONTEND_PORT` and `BACKEND_PORT` to change the other host ports. Run `docker compose down` to stop the stack and keep its data.

### Run the app locally

Install Java 21, Maven and Node.js 22. Prepare the root `.env` as above and start just PostgreSQL with `docker compose up -d db`. Set `DB_URL` in `.env` to match its host port, for example `jdbc:postgresql://localhost:5433/jobradar`. Export the settings into the shell that runs Maven. In a POSIX shell with shell-compatible, quoted values in `.env`, run:

```sh
set -a
. ./.env
set +a
cd backend
mvn spring-boot:run
```

In a second terminal, start the frontend:

```sh
cd frontend
cp .env.example .env.local
npm ci
npm run dev
```

Open http://localhost:3000. The browser uses `NEXT_PUBLIC_API_URL` (default `http://localhost:8080`). Set `API_URL` to override the address used by server-rendered pages when the backend has a different internal hostname. For a different frontend origin, set the backend's `CORS_ORIGIN` to match. Near-me searches require location permission and HTTPS or localhost. Sharing a near-me URL also shares its coordinates.

### MCP server

Build the package from this checkout and connect it to Claude Code:

```sh
cd mcp-server
npm ci && npm run build
claude mcp add jobradar -- node "$(pwd)/dist/index.js"
```

`search_jobs` uses the public API at `http://localhost:8080` by default. Set `JOBRADAR_API_URL` to use another backend. For `match_cv`, set `JOBRADAR_TOKEN` to the JWT from `POST /api/auth/login` and upload your CV in the web app. After npm publication, clients can launch the server with `npx -y jobradar-mcp`. See the [MCP setup and tool reference](mcp-server/README.md) for Claude Code and Claude Desktop configuration.

## Testing

Run the backend suite with Java 21, Maven and a running Docker engine. Testcontainers starts its own PostgreSQL instance. Run the frontend checks with Node.js 22.

```sh
(cd backend && mvn -B clean test)
(cd frontend && npm ci && npm run lint && npm run build)
```

Run the Chromium suite from the repository root. The override uses a separate Compose project and database volume, seeds three jobs on an empty database, disables crawling and clears both AI keys. Prepare the root `.env` with a nonempty `JWT_SECRET` first. Compose evaluates the base file before applying the fixed e2e secret.

```sh
docker compose -f docker-compose.yml -f docker-compose.e2e.yml up -d --build --wait
(cd e2e && npm ci && npx playwright install --with-deps chromium && npx playwright test)
docker compose -f docker-compose.yml -f docker-compose.e2e.yml down -v
```

Playwright defaults to `BASE_URL=http://localhost:3000` and `API_URL=http://localhost:8080`. If port 3000 is busy, set `FRONTEND_PORT=3001` for Compose and export `BASE_URL=http://localhost:3001` for Playwright. If you change `BACKEND_PORT`, export the matching host URL as `API_URL` for Playwright.

## Architecture

See [ARCHITECTURE.md](ARCHITECTURE.md).

## License

MIT
