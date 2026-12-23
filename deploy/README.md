# Deploying MORI (staging and production)

One compose file (`docker-compose.prod.yml`) runs both environments. The env file decides which one it is.

```text
Internet -> edge nginx (TLS) -> admin nginx (UI, /api, /ws) -> backend -> PostgreSQL + Redis
```

Only the edge proxy is reachable from outside. `/actuator`, `/swagger-ui`, `/v3/api-docs` and `/api/v1/dev` return 404 there.

## One-time server setup

1. A Linux server with Docker and the Compose plugin; DNS names for staging and production pointing at it.
2. TLS certificates (for example `certbot certonly --webroot -w /opt/mori/certbot-webroot -d admin.example.com`).
   `TLS_CERT_DIR` must contain `fullchain.pem` and `privkey.pem`.
3. In `/opt/mori` (or your `DEPLOY_DIR`): copy `.env.production.example` to `.env.production` and
   `.env.staging.example` to `.env.staging`, then fill every value. Use different secrets for each environment.
4. Create the backup folders named in the env files (`BACKUP_DIR`).

## Start or update by hand

```bash
docker compose -p mori-prod --env-file .env.production -f docker-compose.prod.yml up -d --build
docker compose -p mori-prod --env-file .env.production -f docker-compose.prod.yml ps
```

Staging is the same with `-p mori-staging --env-file .env.staging` (use different `HTTP_PORT`/`HTTPS_PORT` if it shares
the server). Add `--profile monitoring` to also start Prometheus and Grafana; Grafana listens on `127.0.0.1` only, so use
`ssh -L 3000:127.0.0.1:3000 you@server` and open http://localhost:3000 (dashboard: MORI > MORI backend).

## Automatic deploys (GitHub Actions)

`.github/workflows/deploy.yml` builds both images, pushes them to GitHub Container Registry, then:

- every push to `main` deploys to staging;
- a tag such as `v1.0.0` deploys to production after the `production` environment is approved.

Repository settings: environments `staging` and `production` (add required reviewers to production); per environment the
secrets `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY` and the variable `DEPLOY_DIR`.

## Pickup QR scanning

Kitchen staff scan the customer's QR from Kitchen > Scan pickup QR. The browser camera only works over HTTPS (the edge proxy
provides it) or on localhost, and the staff member must allow camera access once. Without a camera, a handheld USB or
Bluetooth scanner works (it types the code into the box), or the code can be pasted. The scan only shows the order; the
order is completed when staff press Hand over and complete.

## Backups

The `db-backup` service writes `mori-<timestamp>.dump` to `BACKUP_DIR` every 24 hours and deletes dumps older than
`BACKUP_KEEP_DAYS`. Copy that folder off the server too (object storage or another machine); a backup on the same disk
does not survive losing the server. Restore:

```bash
docker compose -p mori-prod stop edge admin backend
deploy/backup/restore.sh mori-prod /var/backups/mori/mori-20261012T020000Z.dump
docker compose -p mori-prod --env-file .env.production -f docker-compose.prod.yml up -d
```

Test a restore on staging before you need it.

## Before real customers

- `OTP_DEV_MODE=false`, `PAYMENT_MOCK_ENABLED=false` (the production template already does this).
- Implement `SmsSender` for your SMS provider.
- Payments use Bakong KHQR: set `PAYMENT_PROVIDER=bakong` and the `BAKONG_*` values (see below). Test on the sandbox
  (`BAKONG_BASE_URL=https://sit-api-bakong.nbc.gov.kh`) from staging first.
- Sign in with the bootstrap admin and change its password.

## Bakong KHQR payments

How it works: for each QR payment the backend builds a fixed-amount KHQR that expires after `BAKONG_QR_TTL_MINUTES`,
shows it in the app, and every `BAKONG_POLL_INTERVAL_MS` asks the Bakong Open API
(`/v1/check_transaction_by_md5`) whether it was paid. Only that confirmation, with the amount checked, marks the order
paid. A QR nobody paid in time becomes a failed payment so the customer can retry. Bakong does not call back, so there
is no webhook to register.

Settings: `BAKONG_API_TOKEN` (from your Bakong Open API registration; tokens expire, so renew it before then and
restart the backend), `BAKONG_ACCOUNT_ID`, and for a merchant account `BAKONG_MERCHANT_ID` and `BAKONG_ACQUIRING_BANK`
exactly as your bank gave them. The backend refuses to start if a value is missing or not plain ASCII.

Check before launch (these come from public descriptions of the KHQR format and the Open API, not your bank's
paperwork): pay a real KHQR on the sandbox from a banking app, confirm the merchant name appears, the amount is
correct, and the order turns paid. If the app rejects the QR, compare the generated string with one from your bank.
Refunds are not automatic: a refund needed after payment shows in Admin > Orders > refund queue and is returned to the
customer manually through your bank.
