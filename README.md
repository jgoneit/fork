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

Docker is the only local prerequisite. Node.js, Java, Gradle, PostgreSQL, and
the production-style frontend web server run in containers.

Run the backend test suite:

```bash
docker compose run --rm backend-test
```

Build and start the frontend and API with PostgreSQL and HashiCorp Vault:

```bash
docker compose up --build --wait
curl --fail http://localhost:3000/healthz
curl --fail http://localhost:3000/readyz
curl --fail http://localhost:8080/actuator/health
```

Open the application at `http://localhost:3000`. The frontend container serves
the compiled SPA and proxies same-origin `/api/**` requests to the backend, so
the browser does not need CORS access to a separate API origin. Direct visits to
SPA routes such as `/plans/{planId}` and `/s/{shareToken}` fall back to
`index.html`.

Do not open `apps/frontend/index.html` or `apps/frontend/build/index.html`
directly. Those files are inputs or outputs of the HTTP-served SPA, not
standalone documents; opening them with a `file://` URL cannot provide the
router or same-origin API connection.

OpenAPI documentation is enabled in every environment by default:

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`

Swagger UI is configured as a read-only API explorer, so request submission is
disabled. To disable the documentation endpoints for a deployment, set both
`SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false`.

## API compatibility note

This version intentionally tightens the `/api/v1` contract. Existing API
clients must be updated together with the backend:

- `POST /api/v1/places`, `POST /api/v1/plans`, and
  `POST /api/v1/shared-plans/{shareToken}/forks` require an
  `Idempotency-Key` of at most 128 characters. A new request returns `201`,
  replaying the same key and payload returns the existing resource with `200`,
  and reusing the key for a different payload returns `409`.
- Owned-plan responses expose the boolean `forked` summary instead of embedding
  `sourceAttribution`.
- Publication and shared-plan responses omit owner and source-plan identifiers
  and return only `shareToken`, `publishedAt`, and the public `plan` snapshot.

No compatibility shim is provided for the previous payload shapes. Regenerate
clients from `/v3/api-docs` or update handwritten adapters before deploying the
backend. Flyway applies the supporting V7 indexes and V8 idempotency tables on
startup; take a database backup before rollout and do not remove V8 tables
while requests may still reference their replay records.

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

`FRONTEND_PORT`, `BACKEND_PORT`, `POSTGRES_DB`, and `POSTGRES_USER` can be set
through environment variables. `FRONTEND_BACKEND_UPSTREAM` changes the internal
backend origin used by the frontend reverse proxy at container startup and
defaults to `http://backend:8080`; it must be an `http://` origin without a path.
`FRONTEND_PUBLIC_SCHEME` controls the validated scheme forwarded to the backend
and defaults to `http`. The persisted database identity is bound to the initial
database values; changing either `POSTGRES_DB` or `POSTGRES_USER` later fails
closed instead of pointing the backend at a different database. Database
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

For a deployment, terminate TLS at a trusted platform ingress, expose only the
frontend, and keep the backend on a private network. Set the frontend image's
`PUBLIC_SCHEME=https`; Nginx overwrites any client-supplied
`X-Forwarded-Proto` with that validated value before the backend processes
forwarded headers. Keep `BACKEND_UPSTREAM` on the internal HTTP network, inject
backend Vault credentials through the platform secret mechanism, and disable
Swagger/OpenAPI endpoints unless they are intentionally published.
`X-Demo-Owner-Id` remains a demo identity header, not authentication; do not
expose this stack as a public multi-user service until it is replaced with an
authenticated principal-to-owner mapping.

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
