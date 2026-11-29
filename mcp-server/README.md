# jobradar-mcp

A stdio MCP server for finding IT internships and early-career jobs in Vietnam. Search is public. CV ranking and coaching use the CV already uploaded to your JobRadar account.

## Run from this checkout

Start the JobRadar backend, then run `npm ci && npm run build` in `mcp-server/` with Node.js 22. Register the built server with Claude Code using an absolute path:

```sh
claude mcp add jobradar -- node /absolute/path/to/mcp-server/dist/index.js
```

For Claude Desktop, use `node` as the command and the absolute path to `dist/index.js` as its only argument. The environment settings below work with either launch method.

## npm setup after publication

Once published, `npx -y jobradar-mcp` downloads and runs the package. The runtime requires Node.js 20 or later.

### Claude Code

```sh
claude mcp add jobradar -e JOBRADAR_API_URL=http://localhost:8080 -e JOBRADAR_TOKEN="$JOBRADAR_TOKEN" -- npx -y jobradar-mcp
```

Set the JWT in your shell first, or omit the token option for public search. Use `claude mcp get jobradar` to check the connection.

### Claude Desktop

Add this entry to `claude_desktop_config.json` and restart Claude Desktop. Replace the token placeholder for personal tools or remove that environment entry for search only.

```json
{
  "mcpServers": {
    "jobradar": {
      "command": "npx",
      "args": ["-y", "jobradar-mcp"],
      "env": {
        "JOBRADAR_API_URL": "http://localhost:8080",
        "JOBRADAR_TOKEN": "<your JWT>"
      }
    }
  }
}
```

## Configuration and sign-in

`JOBRADAR_API_URL` defaults to `http://localhost:8080`. Point it at your trusted JobRadar backend. `JOBRADAR_TOKEN` takes the raw JWT. To obtain one, send `POST /api/auth/login` with `Content-Type: application/json` and a body such as `{"email":"you@example.com","password":"your-password"}`. Copy the `token` field from the response. Alternatively, sign in to the web app and copy `jobradar.token` from its local storage. Tokens expire after seven days. Update the token and restart the MCP server after signing in again. Keep the token in your private client configuration.

## Tools

| Tool | Inputs | Result |
| --- | --- | --- |
| `search_jobs` | All optional. `q` (title or company), `level`, `district`, `minSalaryMillionVnd`, `lat`, `lng`, `radiusKm`, `page` (default 0), `size` (1–50, default 10). Supply all three location numbers together. | Total matching jobs and one line per posting with id, title, company, level, salary in triệu VND, district, skills, posted date and source URL. |
| `match_cv` | Optional `level` and `limit` (1–50, default 10), or `explainJobId` for coaching on a specific job. | Ranked jobs with similarity percentages. Explanation mode returns a job-detail link, coaching score, matched and missing skills, suggested CV edits and summary. |

Levels are `INTERN`, `FRESHER` and `JUNIOR`. For a 10.5 million VND salary filter, pass `"minSalaryMillionVnd": 10.5`. Successful calls also return structured JSON for programmatic use.

For `match_cv`, upload a PDF at `/cv` in the web app first. Ranking uses the backend's embedding provider. Requesting an explanation sends the CV and job description to the backend's AI coach on a cache miss.

## Development

```sh
npm ci
npm test
npm pack --dry-run
```

Tests build the package, start a local HTTP stub and exercise both direct handlers and a spawned stdio server.

## Publishing

From `mcp-server/`, choose an unused version of `jobradar-mcp` for the release. For a patch release, run `npm version patch --no-git-tag-version` and update the advertised server version in `src/index.ts` to match. Use `minor` or `major` when appropriate.

```sh
npm ci
npm test
npm pack --dry-run
```

Check that the package includes the compiled `dist/index.js` executable. When ready to release, use the npm account with publishing rights to the package.

```sh
npm login
npm publish --access public
```
