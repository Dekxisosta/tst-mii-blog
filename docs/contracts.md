# Shared contracts (M1)

The spec in `docs/spec` decides; this file fixes what it leaves open.

## Decisions

- **Web pages in M1** (human, 1A): Thymeleaf pages for accounts only. Public blog pages are M4.
- **Avatar** (human, 2A): no avatar field until media exists in M3.
- Usernames: 3 to 30 characters of `a-z A-Z 0-9 _ -`, stored in lower case. Emails are stored in lower case.
- Passwords: 12 to 72 characters and at most 72 bytes in UTF-8 (the BCrypt limit), no composition rules. BCrypt cost 12.
- Login needs a verified email. The "not verified" and "deactivated" answers are given only after a correct password.
- Email verification tokens live 24 hours, password reset tokens 30 minutes. Tokens are random (256 bits), single use, stored as SHA-256 hashes. A new token of one type invalidates the older ones of that user.
- A successful password reset also verifies the email, since it proves access to the mailbox. This is the way out for an expired verification link. It revokes all refresh tokens and web sessions of the user.
- Forgot-password always answers 202, whether or not the email exists.
- Role and `enabled` are read from the database on every authenticated request (API and web), so a role change or deactivation works at once. Deactivation also revokes refresh tokens.
- An admin cannot change their own role or deactivate themselves, so one admin always remains.
- The first admin comes from `MII_BOOTSTRAP_ADMIN_USERNAME`, `MII_BOOTSTRAP_ADMIN_EMAIL` and `MII_BOOTSTRAP_ADMIN_PASSWORD`, only when no admin exists.
- `audit_log` is created in M1 for role and status changes, because section 8 requires it. The viewer is M5.
- The JWT key comes from configuration. Without one, `local` and `test` generate a temporary key; `prod` refuses to start.

## Data model beyond spec 6.2

- `users.credentials_version` (integer, starts at 0): goes up on a password reset and on deactivation. Access tokens (claim `ver`) and web sessions carry the version they were made with and are refused once it differs.
- `refresh_tokens.family_id` (uuid): one sign-in. Every rotation stays in the family; a revoked token that is presented again ends the whole family, as does logout.
- `login_attempts` (`account_key` primary key, `attempts`, `locked_until`, `created_at`, `updated_at`): the lockout counters. The key is a SHA-256 hash, so no login name or email is stored.

## Lockout

- 5 consecutive failed logins lock for 15 minutes (`mii.security.lockout.*`), on API and web together. While locked, the right password is refused too; further attempts do not extend the lock.
- A known account has one counter for username and email. Unknown logins are counted and locked the same way, so a lock does not show that an account exists.
- The attempt is counted before the password is checked, so parallel guesses cannot all pass.
- A right password (also of an unverified or deactivated account) and a password reset clear the counter. Counters untouched for a day are deleted.
- The API answers 429 `account-locked` with `Retry-After`; the web form goes to `/login?error=locked`.

## Rate limits

Per client address, on API and web together, as `capacity` requests refilled over `period` (`mii.security.rate-limit.*`):

| Limit | Default |
| --- | --- |
| login | 10 per 1 minute |
| register | 5 per 1 hour |
| forgot-password | 5 per 15 minutes |
| reset-password | 10 per 15 minutes |
| forgot-password-email (per account email, any address, registered or not) | 3 per 1 hour |

- The API answers 429 `rate-limited` with `Retry-After`; the web login goes to `/login?error=limited`. The other web forms call `RateLimiter.check` themselves.
- Buckets are held in memory by each instance, at most `max-entries` (100000) per limit. IPv6 addresses count per /64.
- `X-Forwarded-For` is ignored, except in `prod`, where it is believed only from internal proxies.

## Admin

- `/api/v1/admin/users` and below need ADMIN; the rest of `/api/v1/admin/**` needs EDITOR. Both are refused before the input is checked.
- The user list sorts by `username` (default), `email`, `role`, `enabled` or `createdAt`, optionally followed by `,asc` or `,desc`; 20 per page unless `size` says otherwise.
- A deactivation also ends web sessions and access tokens for good: activating the account again does not bring them back.
- `audit_log.action` is one of `USER_ROLE_CHANGED_TO_USER`, `USER_ROLE_CHANGED_TO_AUTHOR`, `USER_ROLE_CHANGED_TO_EDITOR`, `USER_ROLE_CHANGED_TO_ADMIN`, `USER_ACTIVATED`, `USER_DEACTIVATED`, with `target_type` `USER`. A change that changes nothing writes no entry.

## REST API (base `/api/v1`)

| Endpoint | Request | Success |
| --- | --- | --- |
| POST /auth/register | `{username, email, password}` | 201 `Profile` |
| POST /auth/verify-email | `{token}` | 204 |
| POST /auth/login | `{login, password}` (login = email or username) | 200 `Tokens` |
| POST /auth/refresh | `{refreshToken}` | 200 `Tokens` |
| POST /auth/logout | `{refreshToken}` | 204 |
| POST /auth/forgot-password | `{email}` | 202 |
| POST /auth/reset-password | `{token, password}` | 204 |
| GET /users/me | | 200 `Profile` |
| PUT /users/me | `{displayName, bio}` | 200 `Profile` |
| GET /users/{username} | | 200 `PublicProfile` |
| GET /admin/users?page&size&sort | | 200 page of `AdminUser` |
| PATCH /admin/users/{id} | `{role?, enabled?}` | 200 `AdminUser` |

- `Tokens`: `{accessToken, tokenType: "Bearer", expiresIn, refreshToken}`, `expiresIn` in seconds.
- `Profile`: `{id, username, email, displayName, bio, role, emailVerified, createdAt}`
- `PublicProfile`: `{username, displayName, bio, createdAt}`
- `AdminUser`: `Profile` plus `enabled`.
- Page: `{content, page, size, totalElements, totalPages}`; `size` is at most 100.

Errors are problem details with `type` = `urn:mii:problem:<slug>`. Throw a `DomainException` subclass; validation problems add `errors: [{field, message}]`. Slugs:

| Slug | Status |
| --- | --- |
| validation | 400 |
| invalid-token (verify or reset token unknown, used or expired) | 400 |
| unauthorized, invalid-credentials, invalid-refresh-token | 401 |
| forbidden, email-not-verified, account-disabled, own-account | 403 |
| user-not-found | 404 |
| username-taken, email-taken | 409 |
| rate-limited, account-locked (both with `Retry-After`) | 429 |

## Web pages (session cookie and CSRF)

| Route | Page |
| --- | --- |
| /register | Registration; on success a "check your email" page |
| /login, POST /logout | Login and logout |
| /verify-email?token= | Page with a confirm button that posts the token, so mail scanners do not use it up |
| /forgot-password | Request a reset link |
| /reset-password?token= | Choose a new password |
| /profile | Edit display name and bio |
| /admin/users | User list; change role and status (ADMIN) |

Pages call the same services as the API, never the API over HTTP. Emails link to these routes on `mii.site.base-url`.

## Working rules

- Packages follow spec section 5.4. Templates live in `templates/`, shared fragments in `templates/fragments/`, CSS in `static/css/`.
- Tests with a database extend `support.PostgresTest`. All of them share one database: use `@Transactional` or unique data, never assume empty tables.
- `scripts/dev.sh -- --port <n>` runs the app without Docker; emails land in `target/dev-mail/*.eml`.
- `scripts/test.sh` runs the tests, `scripts/lint.sh --fix` formats.
