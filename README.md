# EscapeHub26

## Overview
EscapeHub is a Spring Boot application for a solo and co-op web-based escape room puzzle game.

## Prerequisites

### Docker
- Docker installed (e.g. Docker Desktop)
- Docker Compose v2
- Access to the published image in GitHub Container Registry (GHCR)

### Local Development
- JDK 17
- Maven
- An IDE such as IntelliJ IDEA or VS Code

## Running with Docker Compose

The backend can be started together with PostgreSQL using a published Docker image from GitHub Container Registry (GHCR). The default `IMAGE_TAG` in `docker-compose.yml` is `v1.0.0`.

Start the application (pulls the image from GHCR and starts backend + PostgreSQL):
```bash
docker compose up
```

Run in the background:
```bash
docker compose up -d
```

Run with a specific version from `version.env` (set `IMAGE_TAG` to a valid published tag in GHCR):
```bash
docker compose --env-file version.env pull
docker compose --env-file version.env up -d
```

Or override `IMAGE_TAG` directly via environment variable:
```bash
IMAGE_TAG=v1.0.0 docker compose up -d
```

View logs:
```bash
docker compose logs -f
```

Stop the application:
```bash
docker compose down
```

Remove containers and database volumes to start with a clean database (**warning:** `-v` deletes persistent database data):
```bash
docker compose down -v
```

## Verify Application Health

Open `http://localhost:8080/actuator/health` or run:
```bash
curl http://localhost:8080/actuator/health
```

Expected response:
```json
{
  "status": "UP"
}
```

## Troubleshooting

### GHCR image cannot be pulled
If Docker reports `denied` or `not found`:
1. Verify the image package name and that the requested `IMAGE_TAG` exists in GitHub Packages.
2. If the package is private, authenticate with a GitHub token that has `read:packages` permission:
```bash
docker login ghcr.io
docker compose --env-file version.env pull
```

### Backend container is not running
Check container status and recent backend logs for startup or database connection errors:
```bash
docker compose ps -a
docker compose logs escapehub-backend --tail 100
```