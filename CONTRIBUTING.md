# Contributing

`main` only changes through pull requests. Each change goes on its own branch,
gets a PR, and merges once CI is green.

## Workflow

```bash
git checkout main && git pull
git checkout -b feature/short-description
# ...make changes, commit...
git push -u origin feature/short-description
gh pr create --fill
```

Branch names: `feature/…`, `fix/…`, `chore/…`, `docs/…`.

CI (`.github/workflows/ci.yml`) runs on every PR:

| Job | What it checks |
|---|---|
| Backend tests | `./mvnw verify`, with Testcontainers running a real Postgres |
| Frontend lint, test and build | `npm ci && npm run lint && npm test && npm run build` |
| Docker images build | Both Dockerfiles still build (needs the two jobs above to pass) |

## Protecting `main`

GitHub enforces the PR-only rule once branch protection is on. One-time setup for
the repo owner (needs `gh auth login`):

```bash
gh api -X PUT repos/MousaAdnan/recleagueapp/branches/main/protection \
  -H "Accept: application/vnd.github+json" \
  --input - <<'JSON'
{
  "required_status_checks": {
    "strict": true,
    "contexts": ["Backend tests", "Frontend lint, test and build", "Docker images build"]
  },
  "enforce_admins": false,
  "required_pull_request_reviews": { "required_approving_review_count": 0 },
  "restrictions": null,
  "allow_force_pushes": false,
  "allow_deletions": false
}
JSON
```

`required_approving_review_count: 0` suits a solo maintainer: a PR and green
checks are still required, but no second reviewer. Raise it when someone else
joins.

## Database changes

Flyway owns the schema. Add a new `src/main/resources/db/migration/V<next>__what.sql`;
never edit one that has already run anywhere. `FlywaySchemaTest` fails if the
entities and the migrations disagree.

## Secrets

Never commit `src/main/resources/application.properties`, `.env`, or API keys. Use
`application.properties.example` and `.env.example` as templates.
