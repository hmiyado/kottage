# Kottage

Kottage is a personal blog application with a Kotlin/Ktor API and a Next.js frontend.

## Repository layout

- [`backend/`](backend/) contains the API, database migrations, and the Docker Compose stack for local development.
- [`frontend/`](frontend/) contains the web app.
- [`api-spec/`](api-spec/) contains the shared OpenAPI definition used to generate backend and frontend code.

## Prerequisites

Use [mise](https://mise.jdx.dev/) to install and activate the tool versions defined in [`mise.toml`](mise.toml).
Install pnpm and use the version declared in the root [`package.json`](package.json).
The backend's Gradle dependency versions are defined in [`backend/gradle/libs.versions.toml`](backend/gradle/libs.versions.toml).
The local API and database stack requires Docker with the Compose plugin.

```sh
mise install node java
pnpm install --frozen-lockfile
```

## Local development

Run the commands below from the repository root.

### Backend

On first setup, copy the sample environment files for local Docker Compose.

```sh
cp backend/.ci.env backend/.env
cp backend/.ci.db-env backend/.db-env
```

Build and start the API and MySQL.

```sh
(cd backend && sh ./scripts/run-on-docker.sh)
```

The API is available at <http://localhost:8080>. Check its readiness at
<http://localhost:8080/api/v1/health>. Local MySQL listens on port 3306.

Stop the stack when you're done.

```sh
(cd backend && docker compose down)
```

### Frontend

Start the development server in a separate terminal.

```sh
(cd frontend && pnpm dev)
```

Open <http://localhost:3000>. The development frontend connects to the local API on port 8080 by default.

## Build and check

Run these commands from the repository root after installing dependencies.

### Backend checks

```sh
(cd backend && ./gradlew installDist)
(cd backend && ./gradlew ktlintCheck)
(cd backend && ./gradlew test)
```

The full backend test suite requires a running API and database.
See the `backend_test` job in [`.github/workflows/ci.yml`](.github/workflows/ci.yml) for the test setup.
To run only the unit tests, use `(cd backend && ./gradlew test -x karate:test)`.

### Frontend checks

```sh
(cd frontend && pnpm build)
(cd frontend && pnpm lint)
(cd frontend && CI=true pnpm test)
```

See [`backend/AGENTS.md`](backend/AGENTS.md) and [`frontend/AGENTS.md`](frontend/AGENTS.md)
for module-specific commands, and [`AGENTS.md`](AGENTS.md) for repository-wide guidance.
