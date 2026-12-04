# CHATORA API — closed technical preview

Deployed endpoint: https://chatora-api.hazhanhasani4268.workers.dev
Worker: chatora-api; D1: chatora-db; Durable Object: ChatHub (SQLite).
Deployment was made via the Cloudflare API using `src/index.js` as the ES module; `migrations/0001_initial.sql` is the applied schema. Cloudflare settings bind DB to D1 and CHAT to ChatHub. Do not reapply the initial Durable Object migration on later deployments. Preserve existing secret bindings when updating.

## Operator setup
In the Cloudflare Dashboard > Workers & Pages > chatora-api > Settings > Variables and Secrets, configure two distinct random secret values of at least 32 characters: BETA_ACCESS_KEY and ADMIN_ACCESS_KEY. Use a password manager to generate them. Do not put these in GitHub or the APK. The API fails closed until both exist. The public health endpoint does not expose secrets or user counts. This is a technical preview with synthetic adult test accounts only, not public registration or production age verification.

## Routes
- GET /health — D1 and Durable Object readiness.
- POST /v1/register — X-Beta-Key header, JSON alias, age (18–120), gender (female/male/other), adultConfirmed:true, testOnly:true, optional city and comma-separated interests. Returns a random bearer token, expires after 7 days.
- GET /v1/me — Authorization: Bearer TOKEN.
- POST /v1/logout — same authentication; revokes token.
- GET /v1/chat — WebSocket upgrade with Authorization: Bearer TOKEN. No query-string tokens.
- GET /v1/admin/reports — X-Admin-Key header.
- POST /v1/admin/ban — X-Admin-Key header, JSON userId; revokes sessions.

## WebSocket protocol
After ready, send {"type":"queue","gender":"any","minAge":18,"maxAge":120,"ghost":false} with optional city and interest. Receive waiting or matched. Mutual filters must match, and previously blocked users cannot match. Send {"type":"message","text":"hello"}; receive message / sent. Other events: cancel, leave, block, report with reason, reveal with consent:true. Mutual reveal exposes only alias, never other identifiers; ghost mode prevents reveal. Reports block the current peer and end the conversation. Text messages are not retained by default; reports currently retain reason, not verified evidence. Sessions and active sockets are capped for closed preview, not production-scale traffic.

## Release blockers
Public auth, verified age assurance, privacy and deletion flow, moderation evidence/appeals, recovery, rate limiting, load tests, admin web UI, full Android integration, friends, coins, VIP, referrals, FCM, public rooms, games, AI, image and voice are not complete. R2 is not enabled on the account; activate only with owner approval. Do not release to real users until safety controls and data handling are implemented and tested.

## Account recovery
Apply the additive `migrations/0003_account_recovery.sql` before updating the Worker. It creates a separate table of domain-separated hashes; raw codes are never stored. Keep the existing D1, Durable Object, enrollment rate limit, and secrets attached. `GET /health` reports `accountRecovery: ready` after deployment.
- A successful `POST /v1/guest/register` now returns a private `recoveryCode` alongside the normal bearer token.
- `POST /v1/account/restore` accepts JSON `{ "code": "..." }`, issues a fresh session for the same non-banned account and keeps its age-verification status.
- Signed-in guest accounts can call `POST /v1/account/recovery-code` to replace their code. It invalidates the prior recovery code without deleting the profile or revoking existing sessions.
