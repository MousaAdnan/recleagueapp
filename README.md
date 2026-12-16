# Dads v Lads: cricket league manager

A web app for running a weekly social cricket league that organises itself in a
WhatsApp group. Players sign themselves up for matches, an automatic waitlist
takes over once a match is full, the organiser generates and publishes balanced
teams from everyone's history in one click, results can be entered by photographing
the paper scorecard, and everyone can talk about the game afterwards.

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
- **No accounts needed to play.** Signing up returns a one-time token stored in the
  player's browser that lets them withdraw later. Only its SHA-256 hash is stored.
- **Optional accounts and league membership.** Anyone can make an account (email and
  password, or Google) and join the league with the invite link from the group chat.
  Admins manage the members register, promote other admins and rotate the invite link.
  Roles are stored in the app's database, never taken from the login token.
- **Balanced teams.** A branch-and-bound search over team splits that balances overall,
  batting and bowling strength (from contributions, runs, wickets and economy) and the
  batting/bowling mix. It handles odd numbers and players with no history, and only uses
  confirmed players. Published teams stay on the match page as two team sheets.
- **Scorecard scanning.** Photograph the paper scorecard, and Google Cloud Vision plus a
  table parser turn it into stat rows. Names are fuzzy-matched to the roster, and the
  organiser reviews everything before a single transactional save.
- **Stats and leaderboards** per player and across the league, including wins and win %.
- **Memorable moments and comments.** Short highlights (optionally tagged with a player)
  go on the match's honours board; comments go in a ledger beneath. Members post under
  their own name; guests can post with a typed name when `GUESTS_ENABLED` is on.
- **Match reports.** Played matches get a newspaper-style report written from the
  scorebook (result, top scorers, best bowling, man of the match, moments), ready to
  paste into WhatsApp. No AI involved.
- **Roster and corrections.** Admins rename or remove players and fix a stat row in
  place.
- **Copy for WhatsApp.** Each signup list and generated team set can be pasted straight
  into the group chat.
- **Usage metrics** for organisers: members, active players, signups per match,
  self-service share and auto-promotions, all counted from an audit log.

## Design

One theme throughout, "The Scorebook": a club scorebook and pavilion honours board on
cream paper. Square corners, structure from ruled lines rather than boxes and shadows,
three typefaces with fixed jobs (Bebas Neue for labels and numbers, Playfair Display
italic for headlines and honoured names, DM Sans for text), and each colour with one job.
Colours are CSS tokens in `frontend/src/index.css`, and screens are built from the
primitives in `frontend/src/components/ui/`.

## Architecture

```mermaid
flowchart LR
  B[Browser<br/>React + TypeScript] -- HTTPS --> C[Caddy<br/>TLS]
  C --> N[nginx<br/>static build + API proxy]
  N --> A[Spring Boot API<br/>Java 21]
  A --> P[(PostgreSQL<br/>Flyway migrations)]
  A -. scorecard photos .-> V[Google Cloud Vision]
  B -. member login<br/>email or Google .-> S[Supabase Auth]
  A -. verifies tokens via JWKS .-> S
```

| Layer | Tech |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, React Router, Vitest |
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Security, OAuth2 Resource Server, Actuator) |
| Database | PostgreSQL 17, schema managed by Flyway |
| Auth | Supabase Auth (email + password, Google; JWT verified against the project's JWKS); roles from the `league_members` table; tokens for account-free signups and guest posts |
| Testing | JUnit 5, Mockito, Spring MockMvc, Testcontainers (real Postgres) |
| Delivery | Docker (multi-stage images), docker compose, GitHub Actions CI, CloudFormation for AWS EC2 |

Who can do what:

| | Guest (no account) | Member | Admin |
|---|---|---|---|
| View matches, signups, teams, stats, reports | ✅ | ✅ | ✅ |
| Sign up for a match, withdraw own signup | ✅ (token) | ✅ (token) | anyone's |
| Comment and add moments | ✅ under a typed name, if `GUESTS_ENABLED` | ✅ under their member name | ✅ |
| Remove a comment or moment | own (token) | own | anyone's |
| Join the league | needs an account | | |
| Create/edit/delete matches, change spots | | | ✅ |
| Generate and publish teams, scan scorecards, save and correct stats | | | ✅ |
| Rename or remove players | | | ✅ |
| Members register, promote admins, rotate invite link, usage metrics | | | ✅ |

A signed-in user who hasn't joined is treated as a guest. "Admin" is `ROLE_ORGANIZER`
in the code.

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

Without Supabase settings the app still runs: public pages, player signups and guest
posts work, and login is switched off.

**Clicking through without Supabase.** Run the backend with a made-up local secret, then
mint tokens for the identities you want to try and paste one into the box at the bottom
of `/login` (development builds only; it is stripped from production builds):

```bash
export SUPABASE_URL=http://localhost:9999 SUPABASE_JWT_SECRET=local-dev-secret-at-least-32-bytes-long
./mvnw spring-boot:run                                        # backend, same two variables
node scripts/dev-token.mjs --sub admin-1 --email admin@example.test --organizer   # first admin
node scripts/dev-token.mjs --sub member-1 --email sam@example.test                # joins with the invite link
```

### Configuration

| Variable | Used by | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | backend | Postgres connection |
| `SUPABASE_URL` | backend, frontend build | Supabase project; required in production |
| `SUPABASE_ANON_KEY` | frontend build | Public anon key for supabase-js |
| `SUPABASE_JWT_SECRET` | backend | Only for Supabase projects on the legacy HS256 secret |
| `GOOGLE_VISION_API_KEY` | backend | Optional; enables scorecard scanning |
| `GUESTS_ENABLED` | backend | `true` (default): anyone can comment and add moments under a typed name. `false`: members only |

The first admin is a Supabase user with `app_metadata.role = "organizer"` (set in the
Supabase dashboard). Everyone after that joins with the invite link and is promoted from
Admin → Members.

## Tests

```bash
./mvnw verify                          # backend; database tests use Testcontainers (needs Docker)
cd frontend && npm run lint && npm test && npm run build
```

The backend suite covers waitlist ordering and promotion, a concurrency test that fails
without the row lock, every security rule for guests, members and admins, Supabase token
verification (signature, issuer, audience, expiry), roles coming only from the members
table, invite codes and the last-admin rule, guest and member posting, a sweep of every
public endpoint for leaked tokens, emails and ids, rate limits, the migrations against
real Postgres, and team-balance properties (e.g. never worse than a snake draft). The
frontend tests cover the WhatsApp formatters, wins and win %, and the match report.

## API

| Method | Path | Access |
|---|---|---|
| GET | `/matches`, `/players`, `/match_player_stats` | public |
| GET | `/matches/{id}/signups` | public: confirmed then waitlist, with positions |
| POST | `/matches/{id}/signups` | public: returns status, position and a cancel token |
| DELETE | `/matches/{id}/signups/{playerId}` | cancel token (`X-Signup-Token`) or organiser |
| POST, PATCH, DELETE | `/matches`, `/matches/{id}` | admin (PATCH `capacity` promotes from the waitlist) |
| POST | `/players` | admin |
| PATCH, DELETE | `/players/{id}` | admin: rename; delete only without stats (409 otherwise) |
| POST | `/matches/{id}/fair-teams` | admin: teams from confirmed players |
| GET | `/matches/{id}/teams` | public: published team sheets |
| PUT, DELETE | `/matches/{id}/teams` | admin: publish (confirmed players only) or take down |
| GET | `/matches/{id}/comments`, `/matches/{id}/moments` | public |
| POST | `/matches/{id}/comments`, `/matches/{id}/moments` | member, or guest with a name when `GUESTS_ENABLED`; guests get an edit token |
| DELETE | `/matches/{id}/comments/{postId}` (and moments) | author (account or `X-Post-Token`) or admin |
| POST | `/match_player_stats`, `/match_player_stats/bulk` | admin (409 if the player already has a row) |
| PATCH, DELETE | `/match_player_stats/{id}` | admin: correct or remove one row |
| GET | `/auth/me` | signed in: email, display name, membership, role |
| GET | `/league` | public: name and whether guests can post |
| POST | `/league/join` | signed in: `{code, displayName}` |
| GET, PATCH, DELETE | `/league/members`, `/league/members/{id}` | admin |
| GET, POST | `/league/invite`, `/league/invite/rotate` | admin |
| POST | `/scorecards/parse` | organiser: photo to draft rows, nothing saved |
| GET | `/admin/metrics?from&to` | admin |
| GET | `/actuator/health` | public: for uptime monitoring |

Errors come back as `{"message": "..."}`.

## Deployment and operations

- [`deploy/aws/README.md`](deploy/aws/README.md): one EC2 instance from CloudFormation,
  HTTPS via Caddy, deploy and backup scripts, uptime monitoring.
- [`CONTRIBUTING.md`](CONTRIBUTING.md): PR workflow, CI checks, branch protection, migrations.
- [`SECURITY_CHANGELOG.md`](SECURITY_CHANGELOG.md): security-relevant changes and why.
- [`SECURITY.md`](SECURITY.md): how to report a vulnerability.

## Project layout

```
src/main/java/com/mousa/recleagueapp/
  controller/   REST endpoints
  service/      signups + waitlist, team sheets, league membership, comments and moments,
                roster, team balancing, scorecard OCR, metrics, audit
  security/     Spring Security rules, Supabase JWT verification, league roles, rate limiting, tokens
  model/ dto/ repository/ exception/ config/
src/main/resources/db/migration/   Flyway migrations
frontend/src/                      React app (pages, components, components/ui primitives, auth, api client)
scripts/dev-token.mjs              local-only login tokens for trying the app without Supabase
deploy/                            Caddyfile, deploy/backup scripts, AWS CloudFormation
```
