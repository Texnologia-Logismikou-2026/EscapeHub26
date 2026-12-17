# EscapeHub26

## Running with Docker Compose

The backend can be started using a published Docker image from GitHub Container Registry (GHCR).

### Prerequisites
- Docker installed
- Docker Compose v2
- Access to the published image in GHCR

### Different sets of commands

Run (pulls the selected image from GHCR and starts the backend + PostgreSQL):
```bash
docker compose up
```

Run in the background:
```bash
docker compose up -d
```

Change the image version by setting `IMAGE_TAG` (e.g. in `.env` or environment):
```bash
IMAGE_TAG=v0.3.0
docker compose down
docker compose up -d
```

View logs:
```bash
docker compose logs -f
```

Stop the application:
```bash
docker compose down
```
## Documentation

- [Οδηγός χρήστη](docs/user-guide.md)
- [Αρχιτεκτονική & ERD](docs/architecture.md)
- [API Reference](docs/api-reference.md)
- [Testing Report](docs/testing-report.md)
