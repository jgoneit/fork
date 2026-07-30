# fork
Fork someone else's travel plan and make it yours.

## Docker-only development

Docker is the only local prerequisite. Java, Gradle, and PostgreSQL run in
containers.

Run the full test suite:

```bash
docker compose run --rm test
```

Build and start the API with PostgreSQL:

```bash
docker compose up --build --wait
curl --fail http://localhost:8080/actuator/health
```

Run another Gradle task without installing Java or Gradle:

```bash
docker compose run --rm test dependencyInsight \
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

`APP_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` can be
overridden through environment variables.

The `test` service mounts the Docker daemon socket so Testcontainers can start
isolated PostgreSQL instances. The application service never receives that
socket. If the daemon uses a non-default socket, set `DOCKER_SOCKET` to its
absolute path before running the test service.
