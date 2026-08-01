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

Build and start the API with PostgreSQL and HashiCorp Vault:

```bash
docker compose up --build --wait
curl --fail http://localhost:8080/actuator/health
```

OpenAPI documentation is enabled in every environment by default:

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`

Swagger UI is configured as a read-only API explorer, so request submission is
disabled. To disable the documentation endpoints for a deployment, set both
`SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false`.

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

`BACKEND_PORT`, `POSTGRES_DB`, and `POSTGRES_USER` can be set through environment
variables on the first initialization. The persisted database identity is bound
to those initial values; changing either `POSTGRES_DB` or `POSTGRES_USER` later
fails closed instead of pointing the backend at a different database. Database
connection properties are stored in Vault KV v2 at `secret/fork`; the backend
does not receive them as environment variables. The local bootstrap creates a
random database password, configures a read-only `fork-backend` AppRole, and
passes bootstrap credentials through Docker volumes mounted read-only by the
consumers. AppRole tokens renew on a one-hour period but have a hard 24-hour
maximum lifetime. The rendered SecretID expires after eight days or 16 logins
and is rotated whenever the bootstrap job runs. For uninterrupted local use,
restart the full Compose project at least weekly so a fresh SecretID is rendered
before that boundary.

The local Vault server uses persistent file storage without TLS and is intended
only for the isolated Compose network. Production deployments must use an
external HA Vault with TLS and a platform identity (for example Kubernetes,
AWS, Azure, or GCP) or a securely brokered AppRole SecretID. Do not copy the
local initialization state or rendered credentials out of their Docker
volumes.

`docker compose down` keeps the PostgreSQL and Vault state aligned for the next
start. `docker compose down --volumes` removes both data stores and all rendered
credentials, so the next start initializes a new Vault and database together.
If Vault state is missing while PostgreSQL data remains, bootstrap intentionally
fails instead of silently rotating the database password away from the existing
database. If only PostgreSQL data is lost, Compose can initialize an empty
database with the persisted Vault credential, but the lost application data is
not recovered. Repositories that already have a pre-Vault `postgres-data`
volume must either migrate that database password into Vault or back up the data
and run `docker compose down --volumes` once; bootstrap will not guess or
overwrite the legacy password.

The local `vault-bootstrap-state` volume contains the unseal key and initial
root token needed to unseal and reconfigure this single-node development Vault.
Treat a copy of that volume as full Vault compromise. This local recovery model
must not be reused in production; use KMS/HSM auto-unseal and separately managed
administrative identities there.

Static KV changes are applied to the application on restart. Restart the full
Compose project with `docker compose down` followed by `docker compose up
--build --wait`; restarting only the sealed local Vault container does not run
the unseal bootstrap job.

The `backend-test` service mounts the Docker daemon socket so Testcontainers can
start isolated PostgreSQL instances. The backend service never receives that
socket. If the daemon uses a non-default socket, set `DOCKER_SOCKET` to its
absolute path before running the backend test service.
