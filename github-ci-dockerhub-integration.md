# Running the app, CI and Docker Hub

- GitHub repository: `vbforge/massage-platform`
- Docker Hub image: `vladbogdadocker/massage-platform`

## Files involved

| File | Purpose |
|---|---|
| `Dockerfile` | Builds the JAR with Maven, then packs it into a Java 21 runtime image |
| `docker-compose.yml` | Local: MySQL, plus the app built from source (profile `app`) |
| `docker-compose.remote.yml` | MySQL plus the app pulled from Docker Hub |
| `.env.example` | Template for `.env` |
| `.github/workflows/ci.yml` | Tests and image publishing |

## Environment (`.env`)

Docker Compose reads `.env` from the project folder. Create it from the template and never commit it.

```
MYSQL_ROOT_PASSWORD=rootpass
MYSQL_PASSWORD=massage
JWT_SECRET=<random string, at least 32 characters>
COOKIE_SECURE=false
APP_TIMEZONE=Europe/Kyiv
```

- The passwords above are for local use only. Use strong ones on a server.
- MySQL applies passwords only when its volume is first created. To change them later, change them inside
  MySQL, or delete the volume with `down -v` (this **deletes all data**).
- `COOKIE_SECURE=true` only when the site is served over HTTPS.

Generate a secret in PowerShell:
```powershell
$b = New-Object byte[] 48
$rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
$rng.GetBytes($b)
[Convert]::ToBase64String($b)
```

## Ways to start

Docker Desktop must be running. The app always uses port 8080, so run one variant at a time.
Check any of them at http://localhost:8080/actuator/health.

### 1. Development: database in Docker, app from Maven
```powershell
docker compose up -d
mvn spring-boot:run
```
Stop the app with `Ctrl+C`, and MySQL with `docker compose down`. Maven does not read `.env`, so keep
`MYSQL_PASSWORD=massage` for this mode.

### 2. Everything in Docker, built from source
```powershell
docker compose --profile app up -d --build
docker compose --profile app ps
docker compose --profile app logs app
docker compose --profile app down
```
Modes 1 and 2 share the same database volume.

### 3. Published image from Docker Hub
Needs only `docker-compose.remote.yml` and `.env`.
```powershell
docker compose -f docker-compose.remote.yml up -d
docker compose -f docker-compose.remote.yml ps
docker compose -f docker-compose.remote.yml logs app
docker compose -f docker-compose.remote.yml down
```
It has its own database volume, and `up` always pulls the newest `latest`.

## Tests
```powershell
mvn -B verify
```
Testcontainers starts its own MySQL, so the Compose database is not needed.

For an end-to-end check, run `postman/massage-platform.postman_collection.json` against a started app.

## CI pipeline

| Event | Build and test | Publish image |
|---|---|---|
| Pull request | yes | no |
| Push to `main` | yes | `latest`, `sha-<short-sha>` |
| Tag `vX.Y.Z` | yes | `X.Y.Z`, `X.Y`, `latest`, `sha-<short-sha>` |

The image is published only if the tests pass. When tests fail, the reports are attached to the run as the
`test-reports` artifact. Images are built for `linux/amd64`.

## Infrastructure setup (once)

### Docker Hub
1. Create the repository `massage-platform` (public).
2. **Account settings → Personal access tokens → Generate new token**, permission **Read & Write**.
   Copy it right away, because it is shown only once.

### GitHub
1. Create the repository `massage-platform`.
2. **Settings → Secrets and variables → Actions → New repository secret**:
   - `DOCKERHUB_USERNAME`: `vladbogdadocker`
   - `DOCKERHUB_TOKEN`: the Docker Hub token
3. Optional: protect `main` so that **Build and test** must pass before merging.

The token lives only in GitHub secrets. If it leaks, delete it on Docker Hub and create a new one.

### First push
From the project folder:
```powershell
git init -b main
git add .
git status        # .env, target/ and .idea/ must not be listed
git commit -m "Massage Salon platform v1"
git remote add origin https://github.com/vbforge/massage-platform.git
git push -u origin main
```

Then check that both jobs are green under **Actions**, and that the tags appear on Docker Hub.

## Release

Optionally set the version in `pom.xml`, commit and push. Then tag:
```powershell
git tag v1.0.0
git push origin v1.0.0
```

## Troubleshooting

| Symptom | Check |
|---|---|
| `Access denied` for the database, or MySQL unhealthy | `.env` passwords differ from the ones the volume was created with |
| App stops with a `JWT_SECRET` message | Set it in `.env`, at least 32 characters |
| `Communications link failure` in tests | The test has no Testcontainers database and is trying `localhost:3307` |
| Port 8080 or 3307 already in use | Stop the other app or Compose project |
| `unauthorized` or `denied` in CI | Secret names, token value and Read & Write permission |
