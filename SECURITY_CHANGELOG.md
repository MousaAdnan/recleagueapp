# Security Changelog

A running log of changes made purely for security reasons.

---

## 2026-05-06

### Credential Externalization
- **File:** `src/main/resources/application.properties`
- **Change:** Moved database configuration to environment variables. `DB_URL` and `DB_USERNAME` use env vars with safe local defaults.
- **Risk mitigated:** Plaintext credentials in source files.

### Safe Config Template
- **File:** `src/main/resources/application.properties.example` *(new)*
- **Change:** Added a committed example config with placeholder values so new developers know the required env vars without exposing real credentials.

### Gitignore Hardening
- **File:** `.gitignore`
- **Changes:**
  - Added `.env`, `.env.*` (with `!.env.example` exception) — prevents accidental commit of environment variable files.
  - Added `.claude/` — prevents Claude Code memory/session files (which may contain personal context) from being committed.

### Overposting / Mass Assignment Fix — Players
- **File:** `src/main/java/com/mousa/recleagueapp/controller/PlayerController.java`
- **Change:** Added `player.SetId(null)` before saving on `POST /players`.
- **Risk mitigated:** A client could send `{"id": 3, "name": "x"}` to overwrite an existing player record. JPA treats a non-null ID as an update (merge), not an insert.

### Overposting / Mass Assignment Fix — Matches
- **Files:** `src/main/java/com/mousa/recleagueapp/controller/MatchController.java`, `src/main/java/com/mousa/recleagueapp/model/Match.java`
- **Change:** Changed `Match.id` from primitive `long` to boxed `Long` (required for null assignment), then added `match.setId(null)` before saving on `POST /matches`.
- **Risk mitigated:** Same overposting vulnerability as above — client-supplied IDs on POST could overwrite existing match records.

### Input Validation — Player Name
- **Files:** `src/main/java/com/mousa/recleagueapp/model/Player.java`, `pom.xml`
- **Change:** Added `@NotBlank` and `@Size(max=100)` to `Player.name`; added `@Valid` to the `createPlayer` controller method; added `spring-boot-starter-validation` dependency.
- **Risk mitigated:** Without validation, a null or empty name would reach the DB and throw an unhandled 500. Now returns a proper 400 with a descriptive message.

---

## 2026-10-05

### Authentication and authorization
- **Files:** `security/SecurityConfig.java`, `security/TokenService.java`, `controller/AuthController.java`, `model/AppUser.java`, `V3__organizers_and_signup_tokens.sql`
- **Change:** Added Spring Security. Every write endpoint and the admin page now require an organizer login. Organizers log in at `POST /auth/login` and get a signed HS256 JWT (12h) sent as a bearer token. Passwords are stored as BCrypt hashes. Reads stay public.
- **Risk mitigated:** Before this, anyone who could reach the API could create, edit or delete matches, players and stats.

### Player self-signup without accounts
- **Files:** `security/SignupTokens.java`, `service/MatchSignupService.java`
- **Change:** Signing up stays open to anyone with the link. Each signup returns a random 256-bit cancel token that the player's browser keeps. Only the token's SHA-256 hash is stored. Withdrawing a signup needs that token (sent in `X-Signup-Token`, compared in constant time) or an organizer login.
- **Risk mitigated:** Anyone could remove anyone else from a match.

### Rate limiting
- **File:** `security/RateLimitFilter.java`
- **Change:** Per-IP limits on `POST /auth/login` (10 per 5 min) and public signups (30 per 10 min). Requests over the limit get a 429.
- **Risk mitigated:** Password guessing and signup spam.

### Login hardening
- **File:** `controller/AuthController.java`
- **Change:** A wrong username and a wrong password give the same message, and both run a BCrypt comparison, so response timing doesn't reveal which usernames exist. The login page only redirects to paths inside the app (`next` must start with a single `/`).

### Secrets
- **Files:** `application-prod.properties`, `application.properties.example`
- **Change:** `JWT_SECRET` (min 32 bytes) is required in the prod profile, and startup fails without it. The first organizer comes from `ADMIN_USERNAME` / `ADMIN_PASSWORD` on first boot, and an existing password is never reset that way.

---

## 2026-10-05 (later): Supabase Auth and more hardening

### Organizer login moved to Supabase Auth
- **Files:** `security/SupabaseJwt.java`, `security/SecurityConfig.java`, `V5__supabase_auth.sql`, `frontend/src/lib/supabase.ts`, `frontend/src/auth/*`
- **Change:** Replaced the app's own username/password accounts with Supabase Auth (free tier). The frontend signs in with `supabase-js`; the API verifies each access token against the project's published signing keys (JWKS, ES256/RS256; legacy HS256 secret optional) and checks issuer, audience (`authenticated`) and expiry. The local `app_users` table is dropped. Password storage, reset, MFA and brute-force protection are now Supabase's job.
- **Authorization:** Organizer rights come only from `app_metadata.role = "organizer"`, which only the service role can set. `user_metadata` is ignored on purpose, because users can edit it themselves.
- **Failure mode:** A token that can't be verified, even when the signing keys are unreachable, gets a 401 and never a 500. Without `SUPABASE_URL` every token is rejected and public features still work. The prod profile refuses to start without it.

### Rate limiting widened
- **File:** `security/RateLimitFilter.java`
- **Change:** Per-IP limits are now 300 requests/min overall, 30 public signups per 10 min, and 30 scorecard scans per hour (each scan is a paid Vision API call). Login throttling is Supabase's.

### Input validation on stats
- **Files:** `dto/MatchPlayerStatsRequest.java`, `dto/BulkStatsRequest.java`
- **Change:** Bounds on runs, wickets, overs, points and team name. A bulk save is capped at 60 rows and validates every row.

### Error responses
- **File:** `application-prod.properties`
- **Change:** Prod never includes stack traces, exception messages or binding errors in error bodies.

### Browser security headers
- **Files:** `frontend/security-headers.conf`, `frontend/nginx.conf`
- **Change:** Content-Security-Policy (scripts from self only; connections to self and Supabase only; no framing; no plugins), Permissions-Policy, COOP, plus the existing nosniff/DENY/Referrer-Policy. They now come from one include used in every location, which fixes nginx dropping them on `/` and `/assets/`. `server_tokens off`.

### Dependency and secret scanning
- **Files:** `.github/workflows/security.yml`, `frontend/package.json`
- **Change:** CodeQL (security-extended, Java and TypeScript), gitleaks secret scanning on full history, and `npm audit --audit-level=high` on PRs and weekly. The first audit flagged react-router 7.13 (GHSA-wrjc-x8rr-h8h6 open redirect, plus others). Upgraded to 7.18.4.

### Image decompression bombs
- **File:** `service/ImageScaler.java`
- **Change:** Scorecard uploads have their pixel dimensions read from the header before decoding. Anything over 60 MP is refused.
- **Risk mitigated:** A tiny file that declares huge dimensions making the server allocate gigabytes and fall over.

---

## 2026-11-11

### Real client address behind Caddy
- **Files:** `deploy/nginx-realip.conf` (new), `docker-compose.prod.yml`, `frontend/nginx.conf`
- **Change:** In the production stack (Caddy → nginx → backend) nginx saw every request as coming from Caddy's container, and passed that address on. The backend's per-IP rate limiter therefore put the whole league in one bucket, so 30 signups in 10 minutes from anyone locked everyone out. nginx now trusts `X-Forwarded-For` only from private Docker addresses, and only in the prod compose file, where Caddy (which overwrites any client-supplied value) is the only thing that can reach it. The plain compose file, where nginx is the edge, is unchanged so clients there cannot spoof their address.
- **Risk mitigated:** One person (or one script) exhausting the shared signup limit for the whole league; rate limits that did not limit per person.

### Usage metrics reachable in production
- **Files:** `frontend/nginx.conf`, `frontend/vite.config.ts`
- **Change:** `/admin/metrics` was not in nginx's API list, so in production the organizer Usage panel got the SPA's HTML instead of JSON. Added an exact-match proxy block (the `/admin` page itself stays a client-side route) and the matching dev-server proxy. The endpoint still requires an organizer token.
