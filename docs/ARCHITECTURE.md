# Fleet Management — Architecture & Delivery Plan

Status: **PoC**, personal showcase of an AWS-native infrastructure. No real users.
Last updated: 2026-12-08

## 1. Decisions

| Topic | Decision |
|---|---|
| Purpose | Proof of concept to present. Optimise for a clean, explainable AWS architecture and low cost, not for HA. |
| AWS | Personal account, region **`eu-central-1` (Frankfurt)**. Console access through IAM Identity Center (single-Region instance, Frankfurt). |
| Backend | Java 21, Spring Boot (latest 4.x), Gradle (Kotlin DSL), modular monolith. Node/Express backend is removed. |
| Database | Amazon DynamoDB, single-table design, on-demand capacity. |
| Auth | Exactly 3 demo users (admin / fleet_manager / driver), managed by the Spring app itself: users in DynamoDB, BCrypt hashes, app-issued JWT. No Cognito. |
| IaC | AWS CDK in **Java**, part of the same Gradle build. |
| Frontend data | RTK Query with an Axios-based `baseQuery`. "Real time" = polling + refetch on focus/reconnect. |
| Domain | None. The app is served from the CloudFront `*.cloudfront.net` domain. |
| Environments | **One environment only** (stack prefix `Fleet`), deployed from `main`. Keep cost minimal; planned to run until end of January 2027. |
| Workflow | Feature branches → PR into `dev` → PR into `main`. `dev` gets CI checks only; push to `main` deploys the single environment. |

## 2. Target architecture

```
                         ┌──────────────── CloudFront (one domain) ────────────────┐
Browser ───────────────► │  /*        → S3 bucket (React build, OAC)                │
                         │  /api/*    → API Gateway HTTP API (HTTPS, throttled)     │
                         └──────────────────────────────┬───────────────────────────┘
                                                        ▼
                                     VPC Link ─► Cloud Map service discovery (SRV)
                                                        ▼
                                   ECS cluster ─ Fargate Spot service (Spring Boot)
                                                        │
                    ┌───────────────────────────────────┼─────────────────────────────┐
                    ▼                                   ▼                             ▼
           DynamoDB table `fleet`              SQS `report-export`            Secrets Manager
           (PITR, Streams on)                         │                     (JWT signing key)
                    │ Streams                         ▼
                    ▼                        Lambda report-export ──► S3 `exports` (presigned URL)
           Lambda stats-aggregator
           (keeps report/dashboard
            aggregate items fresh)
                    ▲
EventBridge Scheduler (daily) ──► Lambda maintenance-scanner ──► marks Overdue, SNS email alert
```

AWS services used: CloudFront, S3, API Gateway (HTTP API + VPC Link), Cloud Map, ECS, Fargate Spot, ECR, DynamoDB (+ Streams), Lambda (Java 21 + SnapStart),
SQS, SNS, EventBridge Scheduler, Secrets Manager, CloudWatch Logs/Alarms, IAM (incl. GitHub OIDC), VPC.

### Why these choices
- **Modular monolith on Fargate**: the domain is small and tightly connected (an assignment touches a vehicle and a driver). One service keeps transactions simple; package-level modules (`vehicle`, `driver`, `assignment`, `maintenance`, `fuel`, `report`) guarded by ArchUnit keep a split cheap later.
- **Lambda only where it beats the app**: scheduled work (would run once per ECS task otherwise), async/heavy work (report export), and event reactions (DynamoDB Streams).
- **API Gateway HTTP API instead of an ALB**: no idle hourly charge (an ALB is ≈ $20/month plus ≈ $7/month for its public IPv4 addresses) — HTTP APIs are billed per request (≈ $1 per million) and VPC Links for HTTP APIs are free. It also adds throttling and a managed HTTPS endpoint. The API Gateway → VPC Link → Cloud Map → Fargate pattern needs no load balancer at all.
- **Fargate Spot**: ≈ 70% cheaper than on-demand Fargate. AWS may stop the task with a 2-minute warning; Spring graceful shutdown handles the `SIGTERM` and ECS starts a replacement (≈ 1–2 min of downtime with one task). A CDK flag (`-c capacity=FARGATE`) switches to on-demand for presentation day.
- **One CloudFront domain**: no CORS, and the SPA can call a relative `/api/v1`.
- **Auth owned by the app instead of Cognito**: for 3 fixed demo users a separate identity service adds setup without adding value. Spring Security handles login, signing and checking of tokens, and roles. Because the backend validates tokens as a standard OAuth2 resource server, moving to Cognito or another OIDC provider later is mostly a configuration change.

### Networking (PoC cost trade-off)
- VPC across 2 AZs with **public subnets only, no NAT gateway** (saves ~€35/month per env).
- Fargate tasks get a public IP for outbound calls (ECR, Secrets Manager, CloudWatch) but their security group only allows inbound traffic on port 8080 **from the VPC Link security group**.
- API Gateway has one route, `ANY /api/{proxy+}`, sent through the VPC Link to the Cloud Map service. The ECS service registers its tasks in Cloud Map (SRV records) automatically.
- CloudFront adds a secret origin header; a servlet filter in Spring rejects `/api` requests without it, so the `execute-api` URL cannot be used directly. Every API call except login also needs a valid JWT.
- Stage throttling (e.g. 20 requests/s, burst 50) caps cost and abuse.
- DynamoDB and S3 reached via **free gateway VPC endpoints**.
- Production-grade alternative (documented, not built): private subnets + NAT or interface endpoints.

## 3. DynamoDB single-table design

Table `fleet`: `PK` (S), `SK` (S), on-demand, PITR, Streams (NEW_AND_OLD_IMAGES).
GSI1 (`GSI1PK`, `GSI1SK`) and GSI2 (`GSI2PK`, `GSI2SK`), both projecting ALL.

| Item | PK | SK | GSI1PK / GSI1SK | GSI2PK / GSI2SK |
|---|---|---|---|---|
| Vehicle | `VEHICLE#<id>` | `META` | `VEHICLES` / `<id>` | — |
| VIN uniqueness lock | `VIN#<vin>` | `VIN` | — | — |
| Driver | `DRIVER#<id>` | `META` | `DRIVERS` / `<lastName>#<id>` | — |
| Assignment | `VEHICLE#<vid>` | `ASSIGN#<startDate>#<id>` | `DRIVER#<did>` / `ASSIGN#<startDate>` | — |
| Maintenance record | `VEHICLE#<vid>` | `MAINT#<date>#<id>` | — | `MAINT` / `<date>#<id>` |
| Maintenance schedule | `VEHICLE#<vid>` | `SCHED#<date>#<id>` | — | `SCHED` / `<date>#<vid>` |
| Fuel record | `VEHICLE#<vid>` | `FUEL#<date>#<id>` | — | — |
| Aggregates (reports) | `STATS` | `FLEET` / `MONTH#<yyyy-mm>` / `VEHICLE#<id>` | — | — |

Access patterns:
1. List vehicles → Query GSI1 `VEHICLES` (≈300 items; grid filters client-side; API also supports paging).
2. Vehicle detail + maintenance + fuel + assignments → one Query on `PK = VEHICLE#<id>` (item collection), split by SK prefix. Newest first via `ScanIndexForward=false` on each prefix.
3. List drivers / driver assignment history → GSI1 `DRIVERS`, GSI1 `DRIVER#<id>`.
4. Maintenance log across the fleet, by date range → GSI2 `MAINT` with `BETWEEN`; vehicle and service-type filters.
5. Schedule: this week / this month / overdue → GSI2 `SCHED` with date range; overdue = date < today and status ≠ Completed.
6. Dashboard and reports → read `STATS` items (kept up to date by the stream Lambda). Until that Lambda exists, computed in the app from a cached query.

Invariants enforced by DynamoDB, not only by code:
- **Unique VIN**: create vehicle = `TransactWriteItems` (put vehicle + put `VIN#` lock with `attribute_not_exists(PK)`). A VIN change deletes the old lock and puts the new one in the same transaction. Failure → HTTP 409.
- **One active driver per vehicle**: assign = transaction (update vehicle META with `attribute_not_exists(currentDriverId)` + put assignment). Unassign has the condition `currentDriverId = :driverId`. Failure → HTTP 409.
- **Logging maintenance updates `lastServiceDate`**: put record + update vehicle in one transaction; mileage must be ≥ the vehicle's mileage at the last service.
- **Optimistic locking**: `version` attribute (`@DynamoDbVersionAttribute`) on vehicle and driver. A stale edit → HTTP 409.

Access: AWS SDK for Java v2 + DynamoDB Enhanced Client. Local: DynamoDB Local in Docker. Tests: Testcontainers.

## 4. Backend (Spring Boot)

- REST under `/api/v1`, errors as RFC 7807 `ProblemDetail`, Bean Validation that mirrors the frontend rules (VIN 17 alphanumeric, year 1990..current year, mileage ≥ 0).
- springdoc-openapi → `openapi.json` → `openapi-typescript` generates the frontend API types.
- Authentication (see §5a): Spring Security OAuth2 Resource Server validating app-issued JWTs; roles from the `role` claim; `@PreAuthorize` per endpoint; a driver can only read data linked to its own driver id.
- Actuator `/actuator/health` used by the ECS container health check (no load balancer health check exists). Graceful shutdown on `SIGTERM` for Spot interruptions. JSON logs to CloudWatch.
- Image built for `linux/amd64`, since Fargate Spot runs on x86_64 (CI builds on GitHub's x86 runners; locally use `docker buildx --platform linux/amd64`).
- Seeder (profile/flag `fleet.seed.enabled`): idempotent load of the existing 300 vehicles plus maintenance, fuel, assignments and drivers.

Main endpoints:
```
GET/POST           /vehicles            GET/PUT/DELETE /vehicles/{id}     GET /vehicles/vin-check?vin=
GET                /vehicles/{id}/maintenance | /fuel | /assignments
GET/POST           /drivers             GET/PUT/DELETE /drivers/{id}      GET /drivers/{id}/assignments
POST               /assignments         POST /assignments/{id}/end
GET/POST           /maintenance/records?vehicleId&from&to&type
GET/POST/PATCH     /maintenance/schedule?range=week|month|overdue
GET                /dashboard/summary   /reports/fleet-overview | /utilization | /costs
POST               /reports/exports     GET /reports/exports/{id}   (async, SQS → Lambda → S3)
POST               /auth/login          POST /auth/logout          GET /auth/me
```

## 5a. Authentication design

- **Users**: DynamoDB items `PK = USER#<username>`, `SK = META` with `passwordHash` (BCrypt), `role` (`ADMIN` / `FLEET_MANAGER` / `DRIVER`), `displayName`, and `driverId` for the driver user. The seeder creates the 3 demo users (`admin`, `manager`, `driver`) and hashes their demo passwords; no plain-text password is stored or shipped in the frontend bundle.
- **Login**: `POST /api/v1/auth/login` checks the BCrypt hash and returns a JWT (HS256, 8 h lifetime, claims `sub`, `role`, `driverId`, `name`). No refresh token in the PoC; the user logs in again after expiry.
- **Token transport**: set as an `HttpOnly`, `Secure`, `SameSite=Strict` cookie, so JavaScript cannot read it (protects against token theft through XSS). CloudFront serves the SPA and the API from one domain, so the cookie is sent automatically; `SameSite=Strict` blocks cross-site requests (CSRF). `POST /auth/logout` clears the cookie.
- **Validation**: Spring Security OAuth2 Resource Server with a `NimbusJwtDecoder` reading the token from the cookie; `NimbusJwtEncoder` issues it. One signing key in Secrets Manager, injected into the ECS task as a secret environment variable; locally it comes from `application-local.yml`.
- **Authorization**: `@PreAuthorize` rules — admin: everything; fleet manager: read + create/update, no delete; driver: read-only, scoped to its `driverId`. The frontend still hides buttons, but the server is the source of truth.
- **Brute force**: API Gateway throttling plus a short lockout after 5 failed logins for a username.

## 5. Frontend changes

- Remove the import of backend mock data and the `localStorage` vehicle fallback; delete the client-side mock users.
- RTK Query `createApi` with an Axios `baseQuery` (adds the bearer token; 401 → sign out). Tag-based invalidation after changes.
- "Real time": `pollingInterval` (30 s) on dashboard and schedule, `refetchOnFocus`, `refetchOnReconnect`.
- Login screen stays; it calls `POST /api/v1/auth/login` instead of checking the local mock users. Session restore on reload calls `GET /auth/me`. Locally, the Vite dev server proxies `/api` to Spring on `:8080`, so the cookie works the same way as behind CloudFront (the `Secure` flag is off in the `local` profile).
- Build the missing pages: drivers, assignment, maintenance schedule/log/create, reports.

## 6. Repository layout

```
frontend/                 React app
backend/                  Spring Boot app
lambdas/
  maintenance-scanner/
  report-export/
  stats-aggregator/
  common/                 shared DynamoDB model/keys
infra/                    CDK app (Java)
docker-compose.yml        DynamoDB Local (+ admin UI)
settings.gradle.kts       one Gradle build: backend, lambdas, infra
.github/workflows/
```

## 7. Infrastructure (CDK, Java)

One CDK app (`infra/`, entry point `FleetInfraApp`), one environment (eu-central-1), stacks named `Fleet-<Stack>`:

| Stack | Contents |
|---|---|
| Network | VPC 10.20.0.0/16 (2 AZ, public subnets only, no NAT), gateway endpoints for DynamoDB and S3 |
| Data | DynamoDB table `fleet` + GSI1/GSI2, on-demand, PITR, Streams. *(Phase 3 adds the JWT signing-key secret.)* |
| Api | Secret `fleet/origin-verify`; ECS cluster with the `FARGATE_SPOT` capacity provider; Fargate service (0.25 vCPU / 1 GB, 1 task, autoscaling to 2 at 70 % CPU, circuit breaker with rollback); Cloud Map namespace `fleet.internal` + SRV service `api`; VPC Link; HTTP API with route `ANY /api/{proxy+}` and stage throttling (20 rps, burst 50); log group (1 week) |
| Async *(Phase 5)* | SQS + DLQ, exports bucket, the 3 Lambdas, EventBridge schedule, SNS topic |
| Web | Private frontend bucket (OAC); CloudFront with a viewer-request function that sends non-file paths to `index.html`, `/api/*` → API Gateway with the `X-Origin-Verify` header; frontend upload + invalidation (`BucketDeployment`) |
| CiCd (deployed once by hand) | GitHub OIDC provider + role `fleet-github-deploy`, assumable only from this repo's `main` branch and allowed only to assume the CDK bootstrap roles |

Notes:
- The backend image is a CDK Docker asset (`backend/Dockerfile`, linux/amd64), pushed to the bootstrap ECR repository, so there is no separate ECR stack. The image only copies the jar built by Gradle, so building it on an ARM Mac needs no emulation.
- `cdk.json` runs `node infra/cdk-app.mjs`, which calls the Gradle wrapper (`:infra:run`). That task builds the backend jar and the frontend first, so `cdk synth` / `cdk deploy` always package current code.
- The origin secret reaches CloudFront as a CloudFormation dynamic reference (`{{resolve:secretsmanager:…}}`), so it never appears in a template. The Spring filter `OriginVerifyFilter` rejects `/api/**` requests without it, so the API Gateway URL is useless on its own.
- `-c capacity=FARGATE` switches the service to on-demand Fargate (for example on presentation day, to avoid a Spot interruption).

Rough cost while running: **≈ $8–12/month** plus VAT — Fargate Spot ≈ $3, the task's public IPv4 address ≈ $3.60, Cloud Map ≈ $0.60, API Gateway, DynamoDB, S3, CloudFront, Lambda, SQS, SNS, ECR and logs ≈ $1–4 together, Secrets Manager ≈ $0.40. Running until end of January: **≈ $12–18** in total.
All resources use `RemovalPolicy.DESTROY` (PoC), so nothing is left behind.
An AWS Budgets alert is set up first. `cdk destroy --all` removes everything when it is not needed.

## 8. CI/CD (GitHub Actions)

- `ci.yml` — on pull requests to `dev`/`main` and pushes to `dev`: frontend lint + build, `./gradlew build` (backend unit + Testcontainers tests, infra template tests).
- `deploy.yml` — on push to `main` (and manually):
  1. `npm ci` (frontend) and `./gradlew build`.
  2. Assume `fleet-github-deploy` with OIDC (no stored AWS keys).
  3. `cdk deploy --all --require-approval never`: CDK builds and pushes the image, updates the stacks (ECS rolling deploy with circuit breaker and rollback), uploads the frontend and invalidates CloudFront.
  4. Writes the app URL to the job summary.
- One-time setup: deploy `Fleet-CiCd` from a laptop, then set the repository **variable** `AWS_DEPLOY_ROLE_ARN` to its `DeployRoleArn` output. Do not add a GitHub `environment:` to the job: it changes the OIDC subject and the role would refuse it.

## 9. Phases

| # | Phase | Done when |
|---|---|---|
| 0 | Foundations | Gradle build, Spring Boot skeleton, DynamoDB Local, table + seed, Node backend removed, frontend reads vehicles from the Java API locally |
| 1 | Walking skeleton on AWS | CDK stacks deployed; app reachable on the CloudFront URL; CI/CD deploys on push to `main` |
| 2 | Core API + RTK Query | Vehicles, drivers, assignments, maintenance, fuel served by the API; frontend mocks deleted |
| 3 | Auth | App-issued JWT login for the 3 users; RBAC enforced on the server; driver data scoped |
| 4 | Missing features | Drivers, assignment UI, maintenance schedule/log/create, reports |
| 5 | Events & Lambdas | Maintenance scanner, report export, stats aggregator |
| 6 | Polish for demo | Alarms + CloudWatch dashboard, README and architecture diagram |

## 10. Local prerequisites

JDK 21, a Docker-compatible engine (Rancher Desktop with the **dockerd (moby)** engine, Docker Desktop or Colima), AWS CLI v2, AWS CDK CLI (`npm i -g aws-cdk`, or `npx aws-cdk@2.1152.0`), Node 20+. Gradle is used through the wrapper.

## 11. Working on macOS and Windows

The repo must build on both without changes. Rules:
- Commit both `gradlew` and `gradlew.bat`; a `.gitattributes` fixes line endings (`*.sh`, `gradlew` → LF, `*.bat` → CRLF, text auto-normalised).
- No bash-only helper scripts for local work: use Gradle tasks or npm scripts (cross-platform). CI scripts can use bash, since GitHub runners are Linux.
- `cdk.json` runs the CDK app in a way that works from cmd, PowerShell and zsh (no `./gradlew` in it).
- No absolute paths in config; local settings live in `application-local.yml` and `.env.local` files with relative paths.
- `.idea/` stays out of Git; each machine sets the JDK once in IntelliJ.

Windows setup: Temurin 21 (`winget install EclipseAdoptium.Temurin.21.JDK`), Rancher Desktop or Docker Desktop with the WSL 2 backend, Node 20+, AWS CLI v2, `npm i -g aws-cdk`, Git with `core.autocrlf=true`.
