# Frontend

React + TypeScript + Vite client for **Fork** — create, share, and reuse editable travel plans.

## Stack

- React 19 + TypeScript
- Vite
- Tailwind CSS v4
- React Router
- TanStack Query
- lucide-react
- Inter (system font fallbacks)

## Design tokens

| Token | Value |
| --- | --- |
| Background | `#FAFAF9` |
| Surface | `#FFFFFF` |
| Border | `#E7E5E4` |
| Text | `#1C1917` / `#78716C` |
| Primary | `#4F46E5` |
| Accent soft | `#EEF2FF` |
| Card radius | 16px |
| Button radius | 12px |

Desktop content max-width ~768px, mobile-first.

## Application routes

| Route | What it does |
| --- | --- |
| `/` | 내 계획 목록 · 새 계획 생성 |
| `/plans/:planId` | 상세 · 일정 추가/순서 · 시작일 · 공유 링크 생성 |
| `/import` | 공유 토큰/링크 입력 |
| `/s/:shareToken` | 공유 일정(읽기 전용) · 내 계획으로 가져오기 |

## Domain flow

1. **Share** — `POST /api/v1/plans/{planId}/publications` → immutable snapshot + `shareToken`
2. **View** — `GET /api/v1/shared-plans/{shareToken}`
3. **Reuse** — `POST /api/v1/shared-plans/{shareToken}/forks` (`startDate` + `Idempotency-Key`)

Plan items store a frozen **Place Snapshot** at add time.

## API connectivity

The browser calls the backend through same-origin `/api/**` paths. During local
Vite development those requests are proxied to `FORK_BACKEND_ORIGIN`, which
defaults to `http://127.0.0.1:8080`. The production image uses an unprivileged
Nginx process and resolves `BACKEND_UPSTREAM` when the container starts; the
default Compose value is `http://backend:8080`. The upstream must be an internal
HTTP origin without a path. `PUBLIC_SCHEME` defaults to `http`; set it to
`https` when TLS terminates at a trusted ingress. Nginx overwrites inbound
`X-Forwarded-Proto` instead of trusting the client-provided value.

The production image is intentionally served from the origin root. Deploying
under a subpath such as `/fork/` requires coordinated Vite base, router basename,
and API-prefix configuration; changing only one of those values is unsupported.

Do not add a silent mock fallback to production requests. `X-Demo-Owner-Id` is
stored as a UUID in `localStorage`, but it is a development identity header and
not authentication. Plan creation, place registration, and shared-plan reuse
send stable idempotency keys so retrying after an ambiguous network failure does
not create duplicate resources.

## Run

```bash
cd apps/frontend
npm ci
npm run dev      # http://localhost:5173
npm test         # API adapters and browser-date policy (vitest)
npm run build
```

Start the deployable full stack from the repository root:

```bash
docker compose up --build --wait
curl --fail http://localhost:3000/healthz
curl --fail http://localhost:3000/readyz
```

Open `http://localhost:3000/` only after the Compose health checks pass. Do not
open `index.html` or `build/index.html` directly from the filesystem: the SPA,
its routes, and `/api/**` calls require an HTTP server. A direct file open now
shows startup guidance instead of an empty white page.

`/healthz` checks the frontend web server. `/readyz` proxies the backend
Actuator health response, so it fails when the application dependency is not
ready. Nginx serves `index.html` for unknown non-API paths so BrowserRouter deep
links work after a reload.
