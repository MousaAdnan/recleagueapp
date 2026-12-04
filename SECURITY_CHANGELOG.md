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
