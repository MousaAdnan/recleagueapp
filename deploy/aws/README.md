# Deploying to AWS

The app runs as one `docker compose` stack on one EC2 instance: Postgres, the Spring
Boot API, nginx serving the React build, and Caddy in front for HTTPS. For a league of
about 70 people that's plenty, and it keeps the whole thing inside the free tier for a
new AWS account's first year.

> **Cost:** t3.micro/t2.micro compute, 30 GB of EBS and one public IPv4 address are
> covered by the free tier for 12 months on new accounts. After that, or on an older
> account, expect a small monthly bill. Check AWS's current pricing before creating
> the stack. Nothing in this repo creates AWS resources by itself.

```
Internet ──443──▶ Caddy (TLS) ──▶ nginx (React build + /api paths) ──▶ Spring Boot ──▶ Postgres
                  └───────────────────────── one EC2 instance, docker compose ──────────────────┘
Member login: browser ⇄ Supabase Auth (email or Google); the API verifies tokens via its JWKS
and reads roles from its own league_members table.
```

## What's here

| File | Purpose |
|---|---|
| `cloudformation.yml` | Security group (80/443 only), IAM role for SSM, the EC2 instance, an Elastic IP. User data installs Docker, Compose, buildx and git, adds swap, and clones the repo to `/opt/recleagueapp` |
| `../../docker-compose.prod.yml` | Production overrides: Caddy with automatic Let's Encrypt certificates, log rotation, a memory cap on the JVM |
| `../Caddyfile` | TLS and HSTS for `$DOMAIN` |
| `../deploy.sh` | Pulls `main`, rebuilds, restarts, and waits for the backend to report healthy |
| `../backup.sh` | Nightly `pg_dump` with 14-day retention, optionally copied to S3 |

## 1. Create the stack

```bash
aws cloudformation deploy \
  --stack-name recleagueapp \
  --template-file deploy/aws/cloudformation.yml \
  --capabilities CAPABILITY_IAM

aws cloudformation describe-stacks --stack-name recleagueapp \
  --query "Stacks[0].Outputs" --output table
```

## 2. Point a hostname at it

Create an `A` record for your domain pointing at the `PublicIp` output. If you don't
have a domain, `<ip-with-dashes>.sslip.io` (e.g. `203-0-113-10.sslip.io`) resolves to
that IP, and Let's Encrypt will issue a certificate for it.

## 3. Configure and start

```bash
aws ssm start-session --target <InstanceId>     # shell on the box, no SSH key needed
sudo -iu ssm-user
cd /opt/recleagueapp
cp .env.example .env
```

Fill in `.env`:

```bash
POSTGRES_PASSWORD=$(openssl rand -base64 24)
SUPABASE_URL=https://<project-ref>.supabase.co   # member login (Supabase Auth)
SUPABASE_ANON_KEY=<anon key>                     # public; never the service_role key
DOMAIN=league.example.com
GUESTS_ENABLED=true           # false = only league members can comment and add moments
GOOGLE_VISION_API_KEY=        # optional, enables scorecard scanning
```

Then:

```bash
chmod 600 .env
./deploy/deploy.sh
```

The first build takes a few minutes on a micro instance. Caddy gets the certificate on
the first HTTPS request. Create your account at `https://<DOMAIN>/login`, then give that
Supabase user `app_metadata.role = "organizer"` (SQL in the local `SECURITY_TODO.md`) and
log in again: you are the first admin. Invite everyone else with the link under
Admin → Members. In Supabase, set Site URL to `https://<DOMAIN>` and add
`https://<DOMAIN>/login` to Redirect URLs (Google and email confirmations return there);
the Google provider's own redirect URI is `https://<project-ref>.supabase.co/auth/v1/callback`.

**Client addresses.** `docker-compose.prod.yml` mounts `deploy/nginx-realip.conf` into the
web container so nginx trusts Caddy's `X-Forwarded-For` (from private Docker addresses
only). That is what lets the API's per-IP rate limits see each visitor rather than
Caddy. Check it after deploying: `docker compose logs web | tail` should show real client
addresses, not `172.x.x.x`. Don't mount that file anywhere nginx is the public edge.

## 4. Backups

```bash
crontab -e
# 15 3 * * * /opt/recleagueapp/deploy/backup.sh >> /home/ssm-user/backup.log 2>&1
```

For off-box copies, create an S3 bucket, give the instance role `s3:PutObject` on it,
and set `BACKUP_S3_URI=s3://<bucket>/recleagueapp` in `.env`.

Restore:

```bash
gunzip -c /var/backups/recleagueapp/cricket_app-<stamp>.sql.gz \
  | docker compose exec -T db psql -U cricket -d cricket_app
```

## 5. Uptime monitoring

`GET https://<DOMAIN>/actuator/health` returns `{"status":"UP"}` when the API and its
database connection are healthy. Point an external monitor at it, e.g. UptimeRobot's
free plan with a 5-minute HTTP(S) keyword check for `"UP"`. Its dashboard records an
uptime percentage over time. That's the figure to quote, and only after it has been
running long enough to mean something.

## Updating

Merge a PR to `main`, then on the instance:

```bash
cd /opt/recleagueapp && ./deploy/deploy.sh
```

Flyway applies new migrations when the backend starts. Hibernate runs with
`ddl-auto=validate` in prod, so a schema mismatch stops the deploy instead of being
"fixed" silently.

## Moving off a single instance later

The images and env-var config carry over. The usual next step is RDS for Postgres
(set `DB_URL` to the RDS endpoint and drop the `db` service), then ECS Fargate or App
Runner for the two app containers behind an ALB. If you put the app behind a load
balancer, change `set_real_ip_from` in `deploy/nginx-realip.conf` to the load
balancer's address range so the rate limiter still sees client addresses.
