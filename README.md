# JobRadar VN

Aggregates IT intern/fresher job posts in Vietnam, filters them by distance, and uses AI to match your CV against each job description.

> Status: in development. See [ROADMAP.md](ROADMAP.md).

<!-- TODO week 4: demo GIF here -->

## Features

- **Job aggregation**: scheduled crawlers (Jsoup) for TopDev and CareerViet, reading schema.org `JobPosting` data, with rate limiting and normalization (salary, level, district).
- **Filters**: stack, level, salary, and distance from your location (OpenStreetMap geocoding).
- **Accounts**: sign in and save jobs.
- **CV matching**: upload a PDF CV; embeddings (pgvector) score it against each JD, and an LLM explains missing skills and suggests CV edits.
- **MCP server**: `search_jobs` and `match_cv` tools so Claude / Claude Code can query JobRadar data. Published on npm.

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

### Backend

Start PostgreSQL from the repository root with `docker compose up -d db`. With Java 21 and Maven installed, set `JWT_SECRET` in your shell to a random secret of at least 32 UTF-8 bytes. Run `mvn spring-boot:run` from `backend/`. See the root `.env.example` for database settings if you use different credentials.

### Frontend

With Node.js 22 and npm installed, run the following in a second terminal.

```sh
cd frontend
cp .env.example .env.local
npm install
npm run dev
```

Open http://localhost:3000. The browser uses `NEXT_PUBLIC_API_URL` (default `http://localhost:8080`). Set `API_URL` to override the address used by server-rendered pages when the backend has a different internal hostname. For a different frontend origin, set the backend's `CORS_ORIGIN` to match. Near-me searches require location permission and HTTPS or localhost. Sharing a near-me URL also shares its coordinates.

Run `npm run build` and `npm run lint` in `frontend/` to check the production build and lint rules. To run the standalone image with a host-based backend on Docker Desktop:

```sh
docker build -t jobradar-frontend .
docker run --rm -p 3000:3000 -e API_URL=http://host.docker.internal:8080 jobradar-frontend
```

Pass `--build-arg NEXT_PUBLIC_API_URL=https://your-api-host` when building for a different browser-facing backend.

### MCP server

```json
{
  "mcpServers": {
    "jobradar": {
      "command": "npx",
      "args": ["-y", "jobradar-mcp"],
      "env": { "JOBRADAR_API_URL": "http://localhost:8080" }
    }
  }
}
```

## Architecture

See [ARCHITECTURE.md](ARCHITECTURE.md).

## License

MIT
