## What and why

<!-- What does this change, and what problem does it solve? -->

## How it was tested

- [ ] `./mvnw verify` passes (needs Docker for the database tests)
- [ ] `cd frontend && npm run lint && npm run build` passes
- [ ] Tried it in the app (describe what you clicked through)

## Checklist

- [ ] Schema changes go in a new `src/main/resources/db/migration/V<n>__*.sql`, never by editing an applied one
- [ ] No secrets committed (`application.properties`, `.env`, API keys)
- [ ] `SECURITY_CHANGELOG.md` updated if this changes auth, validation or data exposure
