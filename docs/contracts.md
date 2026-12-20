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

## M2: content

Database, services, scheduler and REST API only. Public pages are M4, the dashboard M5, the cover image M3 (only the column `posts.cover_media_id`, nullable, no foreign key, not in the API).

### Rules

- A post is **public** only when `status = PUBLISHED` and `deleted_at` is null. Public endpoints show nothing else, to anyone, including the owner.
- Owner actions need role AUTHOR or higher: a demoted author cannot touch their posts. EDITOR and ADMIN may act on any post.
- Acting on another author's post: 404 `post-not-found` if it is not public, 403 `forbidden` if it is.
- A category is required. The migration seeds `Uncategorized` (slug `uncategorized`). A category that has posts, deleted ones included, cannot be deleted (409 `category-in-use`).
- Tags: trimmed, identified by their slug (case does not matter), at most 50 per post, name at most 50 characters.
- Title 1 to 200 characters, excerpt optional up to 500, `contentMd` up to 100000.
- Slugs: `a-z0-9` and single hyphens, at most 100. Generated from the title at creation, with `-2`, `-3` when taken; later title edits keep it. It can be edited until first publication (409 `slug-locked` afterwards, 409 `slug-taken` when in use). A slug is taken if it is a current or an old slug of any other post, deleted ones included.
- Every slug change is kept in `post_slug_history`. `GET /posts/{oldSlug}` answers 301 to the current one only while the post is public, else 404.
- Status: `publishedAt` is set at the first publication and never changes. SCHEDULED needs a future `publishAt` and a post that was never published (409 `invalid-status-change`). Every other change between the four states is allowed.
- The scheduler runs every `mii.posts.scheduler-interval` (30s) and publishes due posts with one conditional update, so a second instance does no harm (no ShedLock). Deleted posts are skipped.
- Delete is soft. Restore works for 30 days, then answers 409 `restore-expired`; the status is kept. A deleted post cannot be edited (404).
- Optimistic locking: `PUT` and status changes carry `version`; a stale one is 409 `stale-version`.
- Revisions: title and Markdown are saved at creation and at every update that changes either; the latest 20 are kept.
- Reading time: words of the rendered text / 200, rounded up, at least 1. Views: each `GET /posts/{slug}` answered 200 adds one, without changing `version` or `updatedAt`.
- Audit: category changes, and changes by an EDITOR or ADMIN to another author's post.

### Endpoints

| Endpoint | Access | Request | Success |
| --- | --- | --- | --- |
| GET /posts?category&tag&author&page&size | public | slugs and username | 200 page of `PostSummary`, newest `publishedAt` first |
| GET /posts/{slug} | public | | 200 `PublicPost`, or 301 |
| GET /me/posts?status&page&size | AUTHOR | | 200 page of `OwnPostSummary`, newest `updatedAt` first, without deleted |
| GET /me/posts?deleted=true | AUTHOR | | own deleted posts |
| GET /me/posts/{id} | Owner or EDITOR | | 200 `Post` (added to the spec: an editor needs the Markdown of a draft) |
| POST /posts | AUTHOR | `{title, contentMd, excerpt?, categoryId, tags?, slug?}` | 201 `Post` (a draft) |
| PUT /posts/{id} | Owner or EDITOR | same, plus `version`; no `slug` keeps it | 200 `Post` |
| PATCH /posts/{id}/status | Owner or EDITOR | `{status, publishAt?, version}` | 200 `Post` |
| DELETE /posts/{id} | Owner or EDITOR | | 204 |
| POST /posts/{id}/restore | Owner or EDITOR | | 200 `Post` |
| GET /posts/{id}/revisions | Owner or EDITOR | | 200 list of `{id, editorUsername, title, contentMd, createdAt}`, newest first |
| GET /categories | public | | 200 list of `Category`, by name |
| POST /categories, PUT /categories/{id} | EDITOR | `{name, slug?, description?}` | 201 / 200 `Category` |
| DELETE /categories/{id} | EDITOR | | 204 |
| GET /tags | public | | 200 list of `{name, slug, postCount}`; only tags of public posts, counting only those |

- `Category`: `{id, name, slug, description}`; name at most 100, description at most 500.
- `PostSummary`: `{title, slug, excerpt, author: {username, displayName}, category: {name, slug}, tags: [{name, slug}], publishedAt, readingTimeMinutes, viewCount}`
- `PublicPost`: `PostSummary` plus `contentHtml`.
- `Post`: `{id, authorUsername, title, slug, excerpt, contentMd, contentHtml, categoryId, tags: [names], status, publishAt, publishedAt, deletedAt, version, readingTimeMinutes, viewCount, createdAt, updatedAt}`
- `OwnPostSummary`: `Post` without `contentMd` and `contentHtml`.
- New slugs: `post-not-found` and `category-not-found` (404; an unknown `categoryId` in a post request is 400), `slug-taken`, `slug-locked`, `stale-version`, `invalid-status-change`, `restore-expired`, `category-in-use`, `category-exists` (409).

## Working rules

- Packages follow spec section 5.4. Templates live in `templates/`, shared fragments in `templates/fragments/`, CSS in `static/css/`.
- Tests with a database extend `support.PostgresTest`. All of them share one database: use `@Transactional` or unique data, never assume empty tables.
- `scripts/dev.sh -- --port <n>` runs the app without Docker; emails land in `target/dev-mail/*.eml`.
- `scripts/test.sh` runs the tests, `scripts/lint.sh --fix` formats.
