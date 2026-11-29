# Single-VPS deployment

Run Caddy on the Ubuntu host and PostgreSQL, Spring Boot and Next.js in Compose. One hostname serves the UI and API. The browser calls `https://jobs.example.org/api/jobs`. Server-rendered pages use the private Compose address `http://backend:8080`.

## Prepare the host

Point your domain's A record (and AAAA if using IPv6) to the VPS. Install Docker Engine with the Compose plugin and Caddy's system service. Allow your SSH port before enabling the firewall, then allow inbound TCP 80 and 443 for Caddy. Keep 3000, 8080 and 5432 closed at the provider firewall. [Docker on Ubuntu](https://docs.docker.com/engine/install/ubuntu/) · [Caddy installation](https://caddyserver.com/docs/install)

Place the checkout at `/srv/jobradar` and run the following as its owner, with access to Docker.

```sh
cd /srv/jobradar
umask 077
cp .env.example .env
chmod 600 .env
```

Edit the root `.env` before the first start. Use `openssl rand -hex 32` twice to generate independent values for the database and JWT.

| Setting | Value |
| --- | --- |
| `JWT_SECRET` | Random signing key of at least 32 UTF-8 bytes. Rotating it invalidates existing tokens. |
| `DB_PASSWORD` | Strong generated password. The Postgres image initializes this on an empty volume. |
| `CORS_ORIGIN` | Exact browser origin, e.g. `https://jobs.example.org`. |
| `NEXT_PUBLIC_API_URL` | Same origin, without `/api`. The frontend appends that path. Compose passes this value at build time. |
| `VOYAGE_API_KEY` | Required for embeddings, CV upload and ranking. Leave empty for search and saved jobs. |
| `ANTHROPIC_API_KEY` | Required alongside Voyage for Claude explanations. |
| `CRAWL_CRON` | Set to `-` during setup. Review source and geocoder policies below before enabling the schedule. |

## Start and check

Use both Compose files for every stack operation. The override supplies the public URLs and restart policies. Keep the default host ports for this Caddyfile.

```sh
export COMPOSE_FILE=docker-compose.yml:docker-compose.prod.yml
docker compose config --quiet
docker compose up -d --build --wait
curl -fsS http://127.0.0.1:8080/actuator/health
```

Save the following as `/etc/caddy/Caddyfile`, replacing the domain. `handle` preserves the API path expected by Spring.

```caddyfile
jobs.example.org {
    handle /api/* {
        reverse_proxy 127.0.0.1:8080
    }
    handle {
        reverse_proxy 127.0.0.1:3000
    }
}
```

```sh
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
curl -fsS 'https://jobs.example.org/api/jobs?size=1'
```

Open the site and sign in to check a browser API call. An empty jobs page is expected before the first crawl. Caddy obtains and renews the public certificate. [Caddy HTTPS setup](https://caddyserver.com/docs/quick-starts/reverse-proxy)

## Enable crawling

Review each board's robots.txt and permitted paths manually. The crawler uses one process, visits sources sequentially, waits three seconds before each board request and retries once. The default six-field cron is `0 0 */6 * * *` in Asia/Ho_Chi_Minh. Startup crawling defaults to false. ITviec is excluded after returning 403 to automated clients.

The public Nominatim endpoint requires an identifying User-Agent, attribution and an absolute ceiling of one request per second. Regularly scheduled scripts are limited to four requests per minute. JobRadar identifies itself as JobRadarBot, serializes lookups, waits one second and caches hits and misses. That delay alone is insufficient for scheduled batches on the public endpoint. For regular crawls set `GEOCODER_BASE_URL` to a compatible private or hosted Nominatim service that permits the workload (base URL before `/search`). Then restore the crawl schedule in `.env` and run `docker compose up -d backend`. [Nominatim usage policy](https://operations.osmfoundation.org/policies/nominatim/)

## Back up and update

Backups contain extracted CV text. Create a private directory with `install -d -m 700 /srv/jobradar-backups` as a user who can write there and access Docker. Add this daily line with that user's `crontab -e`. Cron requires the backslashes before the date format's percent signs.

```cron
15 2 * * * cd /srv/jobradar && umask 077 && dest=/srv/jobradar-backups/jobradar-$(date +\%F).dump && /usr/bin/docker compose -f docker-compose.yml -f docker-compose.prod.yml exec -T db sh -c 'pg_dump -Fc -U "$POSTGRES_USER" "$POSTGRES_DB"' > "$dest.tmp" && mv "$dest.tmp" "$dest"
```

Keep encrypted copies off-host, set a retention period and periodically restore a dump into an empty scratch database with pgvector installed using `pg_restore --exit-on-error --no-owner -d scratch jobradar-YYYY-MM-DD.dump`.

Before updating, take a fresh dump and record the running Git revision. From `/srv/jobradar` run:

```sh
export COMPOSE_FILE=docker-compose.yml:docker-compose.prod.yml
git pull --ff-only
docker compose pull db
docker compose up -d --build --wait
docker compose ps
curl -fsS http://127.0.0.1:8080/actuator/health
```

Flyway applies pending migrations on startup. Preserve the `pgdata` volume across updates. Rebuild the frontend after changing its public API origin.

## Security checklist

- Keep secrets in the private root `.env`. Only the public API origin belongs in the frontend build.
- Verify all three published container ports show `127.0.0.1` in `docker compose ps`.
- Limit SSH to administrators. Expose only Caddy's web ports to visitors.
- Restrict access to Docker and database dumps to trusted operators.
