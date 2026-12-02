# Security policy

## Reporting a vulnerability

Please report security problems privately, not in a public issue.

Use GitHub's private vulnerability reporting: on the repository page go to
**Security → Report a vulnerability**
(https://github.com/MousaAdnan/recleagueapp/security/advisories/new).

Include what you found, how to reproduce it, and what someone could do with it. You
should hear back within a week. Please give a reasonable amount of time for a fix before
talking about it publicly.

## Scope

In scope: this repository's code and its deployment configuration (the Spring Boot API,
the React frontend, nginx/Caddy config, Docker and AWS templates).

Out of scope: Supabase, Google and AWS themselves (report to them), denial of service by
volume, and findings that need a compromised organiser account or device.

## What the app protects

- Organiser (admin) actions need a Supabase login whose user is an ADMIN in our
  `league_members` table, or the first admin set in Supabase `app_metadata`.
- Player signups, guest comments and guest moments need no account; each returns a
  random token that only the same browser holds, and only its SHA-256 hash is stored.
- The league invite code, member emails and Supabase user ids are never returned to the
  public.

How each of these is enforced, and why, is logged in
[`SECURITY_CHANGELOG.md`](SECURITY_CHANGELOG.md).
