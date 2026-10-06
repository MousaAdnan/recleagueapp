# Dads v Lads: cricket league manager

A web app for running a weekly social cricket league that organises itself in a
WhatsApp group. Players sign themselves up for matches, an automatic waitlist
takes over once a match is full, the organiser generates balanced teams from
everyone's history in one click, and results can be entered by photographing the
paper scorecard.

<p>
  <img src="docs/screenshots/match-signups-waitlist.png" alt="Match page with confirmed players and a waitlist" width="68%">
  <img src="docs/screenshots/match-mobile.png" alt="The same page on a phone" width="24%">
</p>

<sub>Screenshots use demo data.</sub>

## Features

- **Self-service signups with an automatic waitlist.** Each match has a set number of spots
  (16 by default). Later signups join a waitlist, and when a confirmed player drops out the
  next person in line is promoted in the same transaction. Signups lock the match row, so
  simultaneous requests can never overfill it.
- **No accounts for players.** Signing up returns a one-time token stored in the
  player's browser that lets them withdraw later. Only its SHA-256 hash is stored.
- **Balanced teams.** A branch-and-bound search over team splits that balances overall,
  batting and bowling strength (from contributions, runs, wickets and economy) and the
  batting/bowling mix. It handles odd numbers and players with no history, and only uses
  confirmed players.
- **Scorecard scanning.** Photograph the paper scorecard, and Google Cloud Vision plus a
  table parser turn it into stat rows. Names are fuzzy-matched to the roster, and the
  organiser reviews everything before a single transactional save.
- **Stats and leaderboards** per player and across the league.
- **Copy for WhatsApp.** Each signup list and generated team set can be pasted straight
  into the group chat.
- **Usage metrics** for organisers: members, active players, signups per match,
  self-service share and auto-promotions, all counted from an audit log.

## Architecture

```mermaid
flowchart LR
  B[Browser<br/>React + TypeScript] -- HTTPS --> C[Caddy<br/>TLS]
  C --> N[nginx<br/>static build + API proxy]
  N --> A[Spring Boot API<br/>Java 21]
  A --> P[(PostgreSQL<br/>Flyway migrations)]
  A -. scorecard photos .-> V[Google Cloud Vision]
  B -. organiser login .-> S[Supabase Auth]
  A -. verifies tokens via JWKS .-> S
```

| Layer | Tech |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, React Router, Vitest |
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Security, OAuth2 Resource Server, Actuator) |
| Database | PostgreSQL 17, schema managed by Flyway |
| Auth | Supabase Auth for organisers (JWT verified against the project's JWKS); signup tokens for players |
| Testing | JUnit 5, Mockito, Spring MockMvc, Testcontainers (real Postgres) |
| Delivery | Docker (multi-stage images), docker compose, GitHub Actions CI, CloudFormation for AWS EC2 |

Who can do what:

| | Anyone | Organiser |
|---|---|---|
| View matches, signups, stats | ✅ | ✅ |
| Sign up for a match | ✅ | ✅ |
| Withdraw a signup | their own (with token) | anyone's |
| Create/edit/delete matches and players, change spots | | ✅ |
| Generate teams, scan scorecards, save stats, see usage | | ✅ |

## Running it

### Everything in Docker

```bash
cp .env.example .env          # fill in POSTGRES_PASSWORD and the Supabase values
docker compose up -d --build
open http://localhost
```

### For development

Needs Java 21, Node 24, and a local Postgres (or `docker run -p 5432:5432 -e POSTGRES_PASSWORD=... postgres:17-alpine`).

```bash
# Backend on :8080
cp src/main/resources/application.properties.example src/main/resources/application.properties
export DB_PASSWORD=...                       # plus SUPABASE_URL for organiser login
./mvnw spring-boot:run

# Frontend on :5173, proxying API calls to :8080
cd frontend
cp .env.example .env.local                   # VITE_SUPABASE_URL / VITE_SUPABASE_ANON_KEY
npm install
npm run dev
```

Without Supabase settings the app still runs: public pages and player signups work,
and organiser login is switched off.

### Configuration

| Variable | Used by | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | backend | Postgres connection |
| `SUPABASE_URL` | backend, frontend build | Supabase project; required in production |
| `SUPABASE_ANON_KEY` | frontend build | Public anon key for supabase-js |
| `SUPABASE_JWT_SECRET` | backend | Only for Supabase projects on the legacy HS256 secret |
| `GOOGLE_VISION_API_KEY` | backend | Optional; enables scorecard scanning |

Organisers are Supabase users with `app_metadata.role = "organizer"`.

## Tests

```bash
./mvnw verify                          # backend; database tests use Testcontainers (needs Docker)
cd frontend && npm run lint && npm test && npm run build
```

The backend suite covers waitlist ordering and promotion, a concurrency test that fails
without the row lock, every security rule, Supabase token verification (signature,
issuer, audience, expiry, role source), rate limits, the migrations against real
Postgres, and team-balance properties (e.g. never worse than a snake draft).

## API

| Method | Path | Access |
|---|---|---|
| GET | `/matches`, `/players`, `/match_player_stats` | public |
| GET | `/matches/{id}/signups` | public: confirmed then waitlist, with positions |
| POST | `/matches/{id}/signups` | public: returns status, position and a cancel token |
| DELETE | `/matches/{id}/signups/{playerId}` | cancel token (`X-Signup-Token`) or organiser |
| POST, PATCH, DELETE | `/matches`, `/matches/{id}` | organiser (PATCH `capacity` promotes from the waitlist) |
| POST | `/players` | organiser |
| POST | `/matches/{id}/fair-teams` | organiser: teams from confirmed players |
| POST | `/match_player_stats`, `/match_player_stats/bulk` | organiser |
| POST | `/scorecards/parse` | organiser: photo to draft rows, nothing saved |
| GET | `/admin/metrics?from&to` | organiser |
| GET | `/actuator/health` | public: for uptime monitoring |

Errors come back as `{"message": "..."}`.

## Deployment and operations

- [`deploy/aws/README.md`](deploy/aws/README.md): one EC2 instance from CloudFormation,
  HTTPS via Caddy, deploy and backup scripts, uptime monitoring.
- [`CONTRIBUTING.md`](CONTRIBUTING.md): PR workflow, CI checks, branch protection, migrations.
- [`SECURITY_CHANGELOG.md`](SECURITY_CHANGELOG.md): security-relevant changes and why.

## Project layout

```
src/main/java/com/mousa/recleagueapp/
  controller/   REST endpoints
  service/      signups + waitlist, team balancing, scorecard OCR, metrics, audit
  security/     Spring Security rules, Supabase JWT verification, rate limiting, signup tokens
  model/ dto/ repository/ exception/ config/
src/main/resources/db/migration/   Flyway migrations
frontend/src/                      React app (pages, components, auth, api client)
deploy/                            Caddyfile, deploy/backup scripts, AWS CloudFormation
```
