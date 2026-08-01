# fork
Fork someone else's travel plan and make it yours.

## Repository layout

```text
apps/
├── backend/   # Spring Boot API and its Gradle/Docker build
└── frontend/  # Frontend application workspace
compose.yaml   # Repository-level local orchestration
```

Each application owns its build files and source tree. Repository-level files
coordinate the applications without making either application the repository
root.

## Docker-only development

Docker is the only local prerequisite. Java, Gradle, and PostgreSQL run in
containers.

Run the backend test suite:

```bash
docker compose run --rm backend-test
```

Build and start the API with PostgreSQL:

```bash
docker compose up --build --wait
curl --fail http://localhost:8080/actuator/health
```

Run another Gradle task without installing Java or Gradle:

```bash
docker compose run --rm backend-test dependencyInsight \
  --dependency junit-jupiter-api \
  --configuration testRuntimeClasspath
```

Stop the application while keeping database data:

```bash
docker compose down
```

Remove the database and Gradle cache volumes as well:

```bash
docker compose down --volumes
```

`BACKEND_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` can be
overridden through environment variables.

The `backend-test` service mounts the Docker daemon socket so Testcontainers can
start isolated PostgreSQL instances. The backend service never receives that
socket. If the daemon uses a non-default socket, set `DOCKER_SOCKET` to its
absolute path before running the backend test service.
