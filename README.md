# MORI Platform

Beverage commerce platform for Cambodian outlets: customer app, admin dashboard, kitchen dashboard, backend.

## Status (Phase 1: backend foundation)

| Area | State |
| --- | --- |
| Infrastructure (Docker Compose: PostgreSQL 16, Redis 7, backend) | Done |
| Database schema, Flyway `V1__init_schema.sql` (full MVP data model) | Done |
| Backend core: config, security, JWT, error handling, OpenAPI, Prometheus metrics | Done |
| Auth: phone + OTP registration/login, refresh rotation with reuse detection, logout, admin email/password login, rate limiting | Done |
| Account: profile get/update, delete account, device sessions | Done |
| Menu and outlets (read APIs), server-side pricing/quote, order engine (Pickup + Self Order, idempotent create, state machine, history), kitchen API, real-time tracking over STOMP WebSocket | Done (Phase 2) |
| Demo catalog (8 drinks, options, 2 outlets, table QR tokens), local stack only | Done |
| Payments: provider interface, mock gateway, signed webhooks, idempotent initiate, duplicate/late-payment protection | Done (Phase 3) |
| Promotions: percent, fixed, free topping, bonus points; member-only, min order, product/outlet targeting, usage limits | Done (Phase 3) |
| Loyalty: append-only points and Reward Bubbles ledger, earn on payment, reversal on refund, balances and history | Done (Phase 3) |
| Notifications: inbox (list, unread count, read, read-all), device token registration, push interface | Done (Phase 3); real FCM delivery not wired |
| Unpaid-order expiry (30 min) | Done |
| Membership cards: link with number + PIN (rate limited), default card, unlink, card payment (atomic), automatic card refund, card history | Done (Phase 4) |
| Rewards: catalog, redeem Reward Bubbles for vouchers, apply a voucher to an order; points redemption as a discount | Done (Phase 4) |
| Home aggregate (`/api/v1/home`) and splash config (`/api/v1/app/config`: market features, maintenance, force-update) | Done (Phase 4) |
| Admin APIs: menu (categories, products, option groups, per-outlet availability), outlets + table QR + staff assignment, promotions, rewards, banners, loyalty rules, customers (search, lock, manual loyalty adjustment), cards (issue, status, top-up), orders (search, status, refund), refund queue, dashboard, notification campaigns, back-office users, audit log | Done (Phase 5) |
| React + Vite admin dashboard and kitchen board (one web app, role-based): dashboard, orders + refund queue, menu, outlets, marketing, customers, cards, campaigns, staff, audit log, live kitchen queue over WebSocket | Done (Phase 6) |
| Flutter customer app (`mobile/`): OTP login, home, menu and customization, cart, checkout (Pickup / Self Order, promotions, vouchers, points), card and QR payment, live order tracking, rewards, cards, notifications, profile, English + Khmer | Code complete, not compiled (Phase 7) |
| Firebase push: backend `FcmPushSender` (stale-token cleanup, tokens removed on logout / session end / account deletion) and app-side registration, foreground banner, tap-to-open | Done (Phase 8), needs your Firebase project to run |
| Redis read-through cache for menu, product detail, featured drinks and outlets, cleared on every admin edit; fail-open if Redis is down | Done (Phase 8) |
| Points expiration: daily job, first-expiring-first-out, appends `EXPIRATION` ledger rows | Done (Phase 8) |
| Payments in the app: failed-payment screen, retry with a fresh idempotency key, change method, payment receipt (method, status, transaction ID) on the order | Done (Phase 8) |
| Granular admin permissions (11 permissions, role defaults + per-user override, enforced per endpoint, Staff page picker) | Done (Phase 8) |
| Production and staging stack: TLS edge nginx, hidden actuator/Swagger/dev endpoints, Redis password, health checks, daily DB backup + restore script, Prometheus + Grafana (optional profile), GitHub Actions deploy (staging on `main`, production on `v*` tags) | Done (Phase 8), see `deploy/README.md` |
| Pickup QR at handover: the customer app shows a signed QR once a pickup order is paid; kitchen staff scan it (camera, handheld scanner or typed code), see the order and confirm the handover. Wrong outlet, forged, not-ready and already-collected codes are refused | Done (Phase 8) |
| Real Bakong KHQR payments (QR generation, polling settlement, expiry); needs your Bakong token/account and a sandbox test | Done, untested against Bakong |
| In-app outlet map (list/map toggle, markers, directions, choose outlet); needs a Google Maps API key | Done (Phase 8) |
| Backend integration tests with Testcontainers (migrations, Redis cache, permissions on the real API), run by `mvn verify` | Done (Phase 8), needs Docker |
| Sentry error tracking for backend, admin and mobile (off unless a DSN is set) | Done (Phase 8) |
| Promotion detail screen (dates, eligibility, limited products and outlets), Quick Order on Home (reorder last drinks), edit cart item, notification detail screen | Done (Phase 9) |
| Image upload for products, banners and promotions: admin Upload button, S3-compatible storage (S3 / R2 / MinIO), only the URL stored in PostgreSQL | Done (Phase 9), needs a bucket in production |
| V1.1 customer features: Favorites, Saved Drinks (customised drinks to reorder in one tap), Coupons (claim by code or from a list, one per order), Membership Tiers (derived from spend, with a bonus-points benefit), Customer Support (requests with a conversation, FAQ, contact details) | Done (Phase 10), see below |
| V1.1 back-office features: Advanced Reports (sales by period / outlet / product, orders, customers, loyalty, promotions, CSV and Excel export) and Customer Segmentation (rule-based segments, live member lists, campaign audience) | Done (Phase 10), see below |

## Run

```bash
cp .env.example .env        # edit secrets first
docker compose up --build
```

- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

With `OTP_DEV_MODE=true` every OTP is `OTP_DEV_CODE` (default `123456`) and is logged instead of sent. Never enable it in production. No SMS provider is wired yet; implement `SmsSender` for your provider.

## Try the auth flow

```bash
curl -X POST localhost:8080/api/v1/auth/otp/request -H 'Content-Type: application/json' \
  -d '{"phone":"012345678"}'

curl -X POST localhost:8080/api/v1/auth/otp/verify -H 'Content-Type: application/json' \
  -d '{"phone":"012345678","code":"123456","deviceId":"dev-1","deviceName":"curl","fullName":"Test User","acceptTerms":true}'

curl localhost:8080/api/v1/me -H "Authorization: Bearer <accessToken>"
```

Admin login: `POST /api/v1/auth/admin/login` with the `BOOTSTRAP_ADMIN_*` credentials.

## Phase 2 API tour

All endpoints below need `Authorization: Bearer <accessToken>` (customer token unless noted).

```bash
curl localhost:8080/api/v1/outlets?lat=11.56\&lng=104.93
curl localhost:8080/api/v1/menu?outletId=f0000000-0000-0000-0000-000000000001
curl localhost:8080/api/v1/menu/products/e0000000-0000-0000-0000-000000000001

# Quote (server prices everything). Size, Sugar and Ice are required for every demo drink.
curl -X POST localhost:8080/api/v1/orders/quote -H 'Content-Type: application/json' -d '{
  "outletId":"f0000000-0000-0000-0000-000000000001","type":"SELF_ORDER",
  "items":[{"productId":"e0000000-0000-0000-0000-000000000001","quantity":2,
    "optionIds":["d0000000-0000-0000-0000-000000000002","d0000000-0000-0000-0000-000000000005",
                 "d0000000-0000-0000-0000-000000000009","d0000000-0000-0000-0000-000000000011"]}]}'

# Create (Idempotency-Key required; Self Order uses the table QR token, Pickup uses pickupTime)
curl -X POST localhost:8080/api/v1/orders -H 'Idempotency-Key: 6f1c...' -H 'Content-Type: application/json' -d '{
  "outletId":"f0000000-0000-0000-0000-000000000001","type":"SELF_ORDER","tableToken":"demo-bkk1-t1",
  "items":[{"productId":"e0000000-0000-0000-0000-000000000001","quantity":1,
    "optionIds":["d0000000-0000-0000-0000-000000000001","d0000000-0000-0000-0000-000000000005","d0000000-0000-0000-0000-000000000009"]}]}'
```

Kitchen: `GET /api/v1/kitchen/orders?outletId=...` and `POST /api/v1/kitchen/orders/{id}/status {"status":"ACCEPTED"}` (staff must be assigned to the outlet through `staff_outlets`; ADMIN/SUPER_ADMIN can act on any outlet).

Real time: connect STOMP to `ws://localhost:8080/ws` with header `Authorization: Bearer <token>`, then subscribe to `/topic/orders/{orderId}` (customer) or `/topic/outlets/{outletId}/orders` (staff). Orders stay in `PENDING_PAYMENT` until the payment phase marks them `PAID`; discounts and points are not applied yet.

Demo data lives in `db/demo` and is loaded by Docker Compose only. Production must use `FLYWAY_LOCATIONS=classpath:db/migration`.

## Phase 3: pay an order end to end (mock gateway)

Requires `PAYMENT_MOCK_ENABLED=true` (set in `.env.example`). Promotion ids are in the demo data
(`a0000000-...-000000000001` 10% off, `...02` $1 off, `...03` free topping, `...04` 50 bonus points).

```bash
# 1. Create an order, optionally with "promotionId":"a0000000-0000-0000-0000-000000000001" (status PENDING_PAYMENT)
# 2. Start a payment. Returns id, qrPayload and providerRef
curl -X POST localhost:8080/api/v1/orders/<orderId>/payments -H "Authorization: Bearer <token>" \
  -H 'Idempotency-Key: pay-1' -H 'Content-Type: application/json' -d '{"method":"QR"}'
# 3. Play the gateway: sends a signed webhook through the real webhook path
curl -X POST "localhost:8080/api/v1/dev/payments/<paymentId>/simulate?status=SUCCESS" -H "Authorization: Bearer <token>"
# 4. The order is now PAID; points, bubbles and inbox messages were created
curl localhost:8080/api/v1/orders/<orderId> -H "Authorization: Bearer <token>"
curl localhost:8080/api/v1/loyalty/summary -H "Authorization: Bearer <token>"
curl localhost:8080/api/v1/notifications -H "Authorization: Bearer <token>"
```

Payment rules enforced by the backend:
- Only a verified gateway webhook (HMAC signature) marks a payment successful and the order `PAID`; the app cannot.
- Duplicate webhooks are ignored; a webhook whose amount differs from the payment is rejected as `FAILED`.
- A payment that arrives after the order was cancelled or already paid becomes `REFUND_REQUIRED` (one `SUCCESS` payment per order is enforced by a unique index).
- Loyalty and notifications run after the payment commits, so a failure there can never undo a payment. The earn and reversal steps are idempotent.

To go live, implement `PaymentProvider` for your Cambodian gateway (`initiate` plus `parseWebhook`), set `PAYMENT_PROVIDER` to its name, and set `PAYMENT_MOCK_ENABLED=false`.

## Phase 4: cards, rewards, points

Demo data: cards `4000000000000001` (balance 25.00) and `4000000000000002` (10.00), both with PIN `1234`; rewards
with ids `90000000-...-000000000001` (free topping, 10 bubbles), `...02` ($1 off, 20), `...03` (free drink, 50).
The demo earns 10 bubbles per $1 so a test order is enough to redeem one.

```bash
# Link a card, then pay an order with it (no webhook: the card is debited atomically and the order becomes PAID)
curl -X POST localhost:8080/api/v1/membership/cards -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' -d '{"cardNumber":"4000 0000 0000 0001","pin":"1234"}'
curl -X POST localhost:8080/api/v1/orders/<orderId>/payments -H "Authorization: Bearer <token>" \
  -H 'Idempotency-Key: pay-card-1' -H 'Content-Type: application/json' -d '{"method":"MEMBERSHIP_CARD"}'

# Redeem a reward and use it (and/or points) on the next order
curl -X POST localhost:8080/api/v1/rewards/90000000-0000-0000-0000-000000000001/redeem -H "Authorization: Bearer <token>"
curl localhost:8080/api/v1/rewards/mine -H "Authorization: Bearer <token>"
# quote/create accept: "userRewardId":"<voucher id>", "pointsToRedeem":200, "promotionId":"..."
curl localhost:8080/api/v1/loyalty/summary -H "Authorization: Bearer <token>"   # includes redeemPointsPerUnit

# Screens
curl localhost:8080/api/v1/home -H "Authorization: Bearer <token>"
curl "localhost:8080/api/v1/app/config?version=1.0.0"
```

Rules enforced by the backend:
- Discounts stack in this order: promotion, then reward voucher, then points; the total never goes below zero.
- Points are redeemed in multiples of the configured rate (default 100 points = $1) and never above the remaining total.
- Cancelling an order gives back its voucher and points; cancelling or refunding a paid order also returns a card payment to the card and reverses points earned.
- A voucher, a card charge and a points redemption can each be used by only one order (unique indexes).
- Card linking is limited to 5 attempts per hour per user; a wrong PIN and an unknown card return the same error.

## Phase 5: admin API tour

Log in as the bootstrap admin, then call `/api/v1/admin/**` with the access token.
`SUPER_ADMIN` and `ADMIN` can use everything except `/admin/users` (SUPER_ADMIN only).

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/admin/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@mori.local","password":"ChangeMe!12345"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["accessToken"])')
AUTH="Authorization: Bearer $TOKEN"

curl localhost:8080/api/v1/admin/dashboard?days=7 -H "$AUTH"
curl "localhost:8080/api/v1/admin/orders?status=PAID&page=0&size=20" -H "$AUTH"
curl localhost:8080/api/v1/admin/catalog/products -H "$AUTH"
curl localhost:8080/api/v1/admin/audit-logs -H "$AUTH"

# Issue a membership card (number is never stored in clear; only its hash and last 4 digits)
curl -X POST localhost:8080/api/v1/admin/cards -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"cardNumber":"4000000000000077","pin":"4321","initialBalance":20.00}'

# Create an outlet manager and assign them to an outlet (they can then use /api/v1/kitchen for that outlet only)
curl -X POST localhost:8080/api/v1/admin/users -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"email":"bkk1.manager@mori.local","password":"long-password-1","fullName":"BKK1 Manager","role":"OUTLET_MANAGER"}'
curl -X PUT localhost:8080/api/v1/admin/outlets/<outletId>/staff/<userId> -H "$AUTH"

# Send a broadcast now (omit scheduledAt) or later
curl -X POST localhost:8080/api/v1/admin/campaigns -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"title":"Weekend deal","body":"10% off all milk teas","category":"PROMOTION","audience":"ALL"}'
```

Back-office rules enforced by the backend:
- Every admin write records who, what, when, before, after and IP in `audit_logs` in the same transaction as the change (the table is append-only). Manual loyalty adjustments, card top-ups, refunds and locks always carry a reason.
- Products, categories and options are disabled (`active=false`), never deleted, so past orders keep their history.
- Admin order status can move to ACCEPTED, PREPARING, READY, COMPLETED or CANCELLED. PAID comes only from a payment and REFUNDED only from the refund action.
- Refunds: card payments return to the card automatically; gateway payments become `REFUND_REQUIRED` (list them with `GET /admin/payments?status=REFUND_REQUIRED`) and are confirmed with `POST /admin/payments/{id}/mark-refunded` after the money is returned through the gateway.
- Admin accounts cannot change their own role or lock themselves; locking or resetting a password ends all of that user's sessions.
- Scheduled campaigns are sent by a background job within about 30 seconds of their time, exactly once.

## Phase 6: admin and kitchen web app (`admin/`)

React 18 + Vite + JavaScript, MUI, React Router, TanStack Query, Axios, React Hook Form + Zod, Recharts, STOMP over WebSocket.
One app, two experiences chosen by role:

| Role | Lands on | Can use |
| --- | --- | --- |
| SUPER_ADMIN | Dashboard | Everything, including Staff |
| ADMIN | Dashboard | Everything except Staff |
| OUTLET_MANAGER / OUTLET_STAFF | Kitchen | Kitchen board for their assigned outlets only |

```bash
docker compose up --build        # admin UI at http://localhost:5173 (nginx proxies /api and /ws to the backend)

# or for development, with the backend already running on :8080
cd admin && npm install && npm run dev      # http://localhost:5173, Vite proxies /api and /ws
npm test                                    # 73 tests
npm run build
```

Sign in with the bootstrap admin (`BOOTSTRAP_ADMIN_*` in `.env`). Kitchen staff accounts are created under Staff, then
assigned to an outlet in Outlets, Tables & staff.

Behaviour worth knowing:
- The browser only talks to one origin; nginx (production) and Vite (development) proxy `/api` and `/ws`, so no CORS setup is needed.
- Tokens refresh automatically: a 401 triggers one shared refresh and the request is retried; a failed refresh signs the user out.
- Kitchen board: new orders appear instantly over the WebSocket (with an optional chime), the list also re-polls every 30 seconds in case the socket drops, orders waiting 10+ minutes are highlighted, and rejecting an order asks for confirmation.
- The UI only offers order moves the backend allows (it mirrors the order state machine); sensitive actions (refund, lock account, loyalty adjustment) require a written reason that goes to the audit log.
- The access and refresh tokens are kept in `localStorage`. Serve the app over HTTPS in production and keep its content free of third-party scripts.

## Phase 7: customer app (`mobile/`)

Flutter + Riverpod + go_router + Dio. See `mobile/README.md` for setup (`flutter create` for the platform folders,
permissions, `--dart-define` options) and a step-by-step walkthrough of the full ordering flow against this backend.
The Dart code was syntax-checked and cross-checked for missing imports, translation keys and routes, but no Flutter SDK
was available to compile it: run `flutter analyze` and `flutter test` first.

## Phase 8: production readiness and remaining MVP gaps

- **Permissions.** `AdminPermission` (VIEW_ORDERS, UPDATE_ORDER, MANAGE_PRODUCTS, MANAGE_OUTLETS, MANAGE_PROMOTIONS,
  MANAGE_CUSTOMERS, MANAGE_LOYALTY, MANAGE_PAYMENTS, SEND_NOTIFICATIONS, VIEW_REPORTS, MANAGE_ADMINS). SUPER_ADMIN has all;
  ADMIN has all except MANAGE_ADMINS; outlet roles have VIEW_ORDERS and UPDATE_ORDER. A SUPER_ADMIN (or anyone with
  MANAGE_ADMINS) can give a user a custom list in Staff. Permissions travel in the access token (`perms` claim), so a change
  applies when that user's token refreshes (within 15 minutes) or they sign in again. Migration `V5__admin_permissions.sql`.
- **Redis cache.** Public menu and outlet reads are cached for at most 5 minutes and cleared immediately after any admin
  catalog or outlet change. Prices are still decided by the server at order time.
- **Points expiry.** Runs daily at 02:15 Cambodia time. Set the expiry in Loyalty rules (`pointsExpiryDays`).
- **Push.** See `.env.example` (`FCM_*`) and the Push section of `mobile/README.md`.
- **Operations.** See `deploy/README.md`. New metric: `mori_orders_status_changes_total{status}`.
- Not compiled here: no Maven or Flutter SDK was available. Run `mvn verify`, `flutter analyze` and `flutter test` first.

## Phase 9: remaining scope gaps

- **Images:** `POST /api/v1/admin/media` (multipart `folder` = products | banners | promotions, and `file`) checks the file really is a JPEG, PNG or WebP (up to 4 MB) and stores it in an S3-compatible bucket, returning the public URL. Local development can use the optional MinIO container in `docker-compose.yml` (start it with `docker compose --profile media up --build` and set `MEDIA_ENABLED=true`; if Docker cannot pull `minio/minio` or `minio/mc`, keep it off and paste image URLs instead) (images at `http://localhost:9000/mori-media`; on an Android emulator use `10.0.2.2` instead of `localhost` in `MEDIA_PUBLIC_BASE_URL`). Production: set the `MEDIA_*` values in `.env.production.example` for a public R2/S3 bucket. With `MEDIA_ENABLED=false` the admin still accepts pasted URLs and Upload answers that storage is not set up.
- **App:** `GET /api/v1/promotions/{id}` now returns start date and the products/outlets a promotion is limited to; the app opens it from the promotions list or a `mori://promotions/<id>` link. Home has a Quick Order card, cart lines have an Edit button, and inbox messages open a detail page.
- **Still open:** real SMS delivery of OTP codes (no provider chosen yet; codes are only logged).

## Phase 10: V1.1 features

Seven features from the "Should-have V1.1" part of the scope, and nothing else. All of them are new tables in `V6__v11_features.sql`; nothing existing was reshaped. Demo content (tiers, coupons, FAQ, segments) is in `db/demo/V1004`.

| Feature | Customer API | Back office |
| --- | --- | --- |
| Favorites | `GET /favorites`, `GET /favorites/ids`, `PUT` / `DELETE /favorites/{productId}` | none needed |
| Saved Drinks | `GET` / `POST /saved-drinks`, `DELETE /saved-drinks/{id}` | none needed |
| Coupons | `GET /coupons/available`, `GET /coupons/mine`, `POST /coupons/claim`; `userCouponId` on quote and order | Marketing > Coupons (`/admin/coupons`, permission `MANAGE_PROMOTIONS`) |
| Membership Tiers | `GET /membership/tier` | Marketing > Membership tiers (`/admin/loyalty/tiers`, `MANAGE_LOYALTY`) |
| Customer Support | `/support/faq`, `/support/contact`, `/support/tickets` (+ `/messages`, `/close`) | Support page (`/admin/support/*`, `MANAGE_CUSTOMERS`) |
| Advanced Reports | none | Reports page (`/admin/reports/{key}`, `/export`, `VIEW_REPORTS`) |
| Customer Segmentation | none | Segments page (`/admin/segments`, `MANAGE_CUSTOMERS`); campaigns can target a segment |

How they behave:

- **Coupons.** A customer claims a coupon into a wallet (by code, or from the coupons the admin marked as listed), then picks it at checkout. One coupon per order. Pricing order is now promotion, reward voucher, **coupon**, points; a coupon can never take the total below zero. A coupon can be limited to products and outlets, have a minimum order, be for members with a card only, and have a total claim limit and a per-customer limit (claiming locks the coupon row, so two customers cannot both take the last one). A cancelled order gives its coupon back. A coupon is switched off, never deleted. The code is locked once anyone has claimed it.
- **Membership tiers.** A customer's tier is derived from the total of their paid orders that were not cancelled or refunded, so nothing is stored and a refund can lower it. Each tier has a spend threshold and a bonus-points percentage: the points a purchase earns are increased by that percentage (rounded down) and recorded in the same `PURCHASE` ledger row, so a refund reverses them with it. The tier at the time of purchase is used, so a tier applies from the order after the one that reached it. Start the first tier at 0 so every customer has one.
- **Customer support.** Categories are Order, Payment, Membership, Missing points, Lost card, Feedback, Other. A reply from the team goes to the customer's inbox (deep link `mori://support/<id>`). A customer reply reopens a resolved request; a closed one cannot be answered. Limits: 5 new requests and 30 replies per hour, 10 open requests at a time.
- **Reports.** Dates are Cambodia time; weeks start on Monday; quiet periods show zeros. "Sales" means paid orders that were not cancelled or refunded. Sales by product uses line totals before order-level discounts. Exports are CSV (UTF-8 with BOM, so Khmer opens correctly in Excel, formulas neutralised) and real `.xlsx` workbooks. PDF export is not included.
- **Segments.** Rules are combined with AND: order count, spend, ordered in the last N days, no order for N days, joined in the last N days, has / has no membership card, membership tier, ordered at an outlet. Members are computed live, so a segment never goes stale. A campaign set to the "segment" audience reaches the segment's members at the moment it is sent.
- **App.** Profile has Favorites, Saved drinks, Coupons and Help and support; the product screen has a heart and "Save this drink"; checkout has a Coupon picker; Rewards shows the tier card; an order has an "Order problem" shortcut. English and Khmer (Khmer is a first draft: have a native speaker review it).

Checked here: the full migration chain (V1 to V6 plus all demo files) on a fresh PostgreSQL 16; every new SQL statement and all report queries against real data; the segment and report builders, the Excel/CSV writers and the pure rules by unit tests; the admin app (`npm test`: 73 tests, `npm run build`); the Dart models by running them on the Dart VM. **Not compiled or run here:** the Spring services and controllers (no Maven repository access) and the Flutter screens (no Flutter SDK). Run `mvn verify`, `flutter analyze` and `flutter test` first, as for the earlier phases.

## Local backend without Docker

Start PostgreSQL and Redis (`docker compose up postgres redis`), then:

```bash
cd backend
export JWT_SECRET="$(openssl rand -base64 48)"
mvn spring-boot:run
```

## Conventions

- Backend owns pricing, payment truth and loyalty balances. Loyalty ledger and audit log are append-only (enforced by DB triggers).
- One order engine serves Pickup and Self Order.
- Schema changes go in new Flyway migrations; never edit an applied one.
