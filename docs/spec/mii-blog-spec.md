# mii-blog: System Specification

Version 0.1 (Draft) · December 20, 2026 · Java / Spring Boot backend platform

## 1. Overview

### 1.1 Purpose

mii-blog is a multi-author blogging platform built on Spring Boot. Authors write, schedule and publish posts; readers browse, search and comment; editors and administrators moderate content and manage the site. This document defines the scope, requirements, architecture, data model, API and delivery plan for release 1.0.

### 1.2 Goals

- Provide a fast, SEO-friendly public blog with server-rendered pages.
- Expose a clean REST API so a future SPA or mobile app can reuse the same backend.
- Support multiple authors with role-based access control.
- Stay simple to run: one deployable JAR backed by PostgreSQL.
- Keep the codebase maintainable through clear layering and automated tests.

### 1.3 Non-goals (v1.0)

- Hosting many independent blogs (multi-tenancy).
- Paid subscriptions or monetization.
- Real-time collaborative editing.
- A native mobile application.
- Social login (Google, GitHub) or other single sign-on providers.
- Multi-language content and a translated interface.

### 1.4 Key terms

- **Post**: an article with a title, Markdown body, category and tags.
- **Slug**: the unique, URL-friendly identifier of a post, for example `my-first-post`.
- **Draft / Published / Scheduled / Archived**: the lifecycle states of a post.
- **Moderation**: the review of comments before or after they become public.

## 2. Users and Roles

| Role | Description | Permissions (cumulative) |
| --- | --- | --- |
| ANONYMOUS | Any visitor | Read published posts, browse, search, read approved comments |
| USER | Registered reader | Comment, edit or delete own comments, manage own profile |
| AUTHOR | Content creator | Create, edit, publish and delete own posts; upload media |
| EDITOR | Content manager | Edit or publish any post; manage categories and tags; moderate comments |
| ADMIN | Site owner | Manage users and roles; change site settings; view statistics |

## 3. Functional Requirements

### 3.1 Authentication and accounts

- **FR-AUTH-01**: A visitor can register with email, username and password, then verify the email through a one-time link.
- **FR-AUTH-02**: A user can log in with email or username. The API issues a short-lived access token and a rotating refresh token.
- **FR-AUTH-03**: A user can reset a forgotten password through an emailed one-time token that expires after 30 minutes.
- **FR-AUTH-04**: A user can log out, which revokes the current refresh token.
- **FR-AUTH-05**: A user can edit their profile: display name, bio and avatar.
- **FR-AUTH-06**: An admin can change a user’s role or deactivate the account.

### 3.2 Posts

- **FR-POST-01**: An author can create a post with title, Markdown body, excerpt, cover image, one category and any number of tags.
- **FR-POST-02**: A post moves through the states DRAFT, SCHEDULED (with a publish date), PUBLISHED and ARCHIVED.
- **FR-POST-03**: The slug is generated from the title and must be unique. It can be edited until first publication. Old slugs redirect (HTTP 301) to the current one.
- **FR-POST-04**: Markdown is converted to sanitized HTML on save. Both versions are stored.
- **FR-POST-05**: Authors can modify only their own posts. Editors and admins can modify any post.
- **FR-POST-06**: Deleting a post is a soft delete, and it can be restored within 30 days.
- **FR-POST-07**: The system keeps the last 20 revisions of each post.
- **FR-POST-08**: Each post shows an estimated reading time and a view count.
- **FR-POST-09**: A scheduler publishes SCHEDULED posts when their publish time arrives.

### 3.3 Categories and tags

- **FR-TAX-01**: Each post belongs to exactly one category and has zero or more tags.
- **FR-TAX-02**: Editors manage categories. Tags are created on the fly when a post is saved.
- **FR-TAX-03**: Category and tag pages list published posts with pagination.

### 3.4 Comments

- **FR-COM-01**: Registered users can comment on published posts. Replies are allowed one level deep.
- **FR-COM-02**: A comment has one of the states PENDING, APPROVED, REJECTED or SPAM. A user’s first comment is held as PENDING; later comments are approved automatically unless flagged.
- **FR-COM-03**: Editors review comments in a moderation queue and can approve, reject or delete them.
- **FR-COM-04**: Comment creation is rate limited per user.

### 3.5 Media

- **FR-MED-01**: Authors can upload JPEG, PNG, WebP or GIF images up to 5 MB.
- **FR-MED-02**: The server verifies the real file type (not just the extension) and generates thumbnails.
- **FR-MED-03**: Storage sits behind an interface with two implementations: local disk and S3-compatible object storage.

### 3.6 Discovery and SEO

- **FR-DIS-01**: Post lists support pagination, sorting, and filtering by category, tag, author and month.
- **FR-DIS-02**: Full-text search covers title, excerpt and body using PostgreSQL full-text search.
- **FR-DIS-03**: The site serves an RSS/Atom feed, `sitemap.xml` and `robots.txt`.
- **FR-DIS-04**: Every public page has a canonical URL, a meta description and Open Graph tags.

### 3.7 Administration

- **FR-ADM-01**: Admins manage users, roles and account status.
- **FR-ADM-02**: Admins edit site settings: site name, description, posts per page and comment policy.
- **FR-ADM-03**: A basic dashboard shows post, comment and view totals.
- **FR-ADM-04**: Administrative actions are written to an audit log.

## 4. Non-Functional Requirements

| Area | Requirement |
| --- | --- |
| Performance | Public post pages: p95 under 300 ms at 100 requests per second on a 2 vCPU instance, using caching and HTTP cache headers |
| Scalability | Application instances are stateless and can scale horizontally behind a load balancer |
| Availability | 99.5% monthly target; health checks and graceful shutdown |
| Security | Aligned with OWASP ASVS Level 2; see section 8 |
| Accessibility | Public pages meet WCAG 2.2 AA |
| Maintainability | At least 80% line coverage on the service layer; automated formatting and static analysis in CI |
| Observability | Structured logs, request correlation IDs, metrics and health endpoints |
| Privacy | Collect only necessary personal data; users can export and delete their account |
| Compatibility | Latest two versions of major browsers; Java 21 runtime |

## 5. Architecture

### 5.1 Style

mii-blog is a **modular monolith** organized by feature. Each feature package follows a layered design: controller, service, repository. Services hold business rules and ownership checks; controllers stay thin; entities are never returned directly from the API (DTOs and mappers sit in between).

The public site is rendered on the server with Thymeleaf for fast first paint and good SEO. The same services also back the REST API under `/api/v1`.

The author and admin dashboard is server-rendered as well, using Thymeleaf with htmx, so v1.0 ships as one JAR with no separate JavaScript build.

### 5.2 Technology stack

| Concern | Choice |
| --- | --- |
| Language | Java 21 (LTS) |
| Framework | Spring Boot (latest stable release at project start), Spring MVC |
| Templates | Thymeleaf |
| Security | Spring Security |
| Persistence | Spring Data JPA with Hibernate |
| Database | PostgreSQL 16 or newer |
| Migrations | Flyway |
| Caching | Caffeine (in process); Redis is optional for multi-node setups |
| Markdown and sanitizing | commonmark-java and OWASP Java HTML Sanitizer |
| DTO mapping | MapStruct |
| API documentation | springdoc-openapi (Swagger UI) |
| Email | Spring Mail (Mailpit for local development) |
| Build | Maven |
| Testing | JUnit 5, Mockito, MockMvc, Testcontainers |
| Packaging and CI | Docker, GitHub Actions |

### 5.3 Request flow

```
Browser / API client
        |
   Security filter chain  (JWT for /api/**, session for web pages)
        |
   Controller  (validation, DTO in / out)
        |
   Service  (business rules, transactions, authorization)
        |
   Repository  (Spring Data JPA)
        |
   PostgreSQL        Media storage (disk or S3)
```

### 5.4 Package layout

```
com.mii.blog
├── MiiBlogApplication
├── common      config, exceptions, base entity, utilities
├── security    JWT service, filters, user details
├── user        accounts, profiles, admin user management
├── post        posts, revisions, slug history, scheduler
├── taxonomy    categories and tags
├── comment     comments and moderation
├── media       uploads and storage backends
├── search      full-text search
├── feed        RSS/Atom, sitemap, robots
├── admin       settings, dashboard, audit log
└── web         Thymeleaf controllers and templates
```

Each feature package contains its own controller, service, repository, entity, dto and mapper classes.

## 6. Data Model

### 6.1 Conventions

- Primary keys are UUIDs, which avoids guessable IDs in URLs and APIs.
- All timestamps are stored in UTC as `timestamptz`.
- Entities extend a base class with `created_at` and `updated_at`.
- Posts use optimistic locking through a `version` column.
- Schema changes are made only through Flyway migrations.

### 6.2 Tables

| Table | Key columns |
| --- | --- |
| users | id, username (unique), email (unique), password\_hash, display\_name, bio, avatar\_media\_id, role, enabled, email\_verified |
| posts | id, author\_id, category\_id, title, slug (unique), excerpt, content\_md, content\_html, cover\_media\_id, status, publish\_at, published\_at, view\_count, deleted\_at, version |
| categories | id, name, slug (unique), description |
| tags | id, name, slug (unique) |
| post\_tags | post\_id, tag\_id (composite primary key) |
| post\_revisions | id, post\_id, editor\_id, title, content\_md, created\_at |
| post\_slug\_history | id, post\_id, old\_slug (unique), created\_at |
| comments | id, post\_id, author\_id, parent\_id (nullable), body, status, created\_at |
| media | id, owner\_id, original\_filename, content\_type, size\_bytes, storage\_key, width, height |
| refresh\_tokens | id, user\_id, token\_hash, expires\_at, revoked\_at |
| verification\_tokens | id, user\_id, type (EMAIL or PASSWORD\_RESET), token\_hash, expires\_at, used\_at |
| site\_settings | key (primary key), value |
| audit\_log | id, actor\_id, action, target\_type, target\_id, created\_at |

### 6.3 Relationships

- A user has many posts, comments and media items.
- A category has many posts; a post has one category.
- Posts and tags are many-to-many through `post_tags`.
- A comment belongs to one post and one user, and may reference one parent comment.
- A post has many revisions and many historical slugs.

### 6.4 Indexes

- `posts (status, published_at DESC)` for the public listing.
- `posts (author_id)` and `posts (category_id)` for filtered lists.
- A GIN index on a generated `tsvector` column of `posts` for full-text search.
- `comments (post_id, status, created_at)` for thread loading.
- Unique indexes on every slug, on `users.email` and on `users.username`.

## 7. Interfaces

### 7.1 REST API conventions

- Base path `/api/v1`; JSON requests and responses.
- Paged responses return `content`, `page`, `size`, `totalElements` and `totalPages`. Query parameters are `page`, `size` and `sort`.
- Errors use the RFC 9457 Problem Details format (Spring `ProblemDetail`), with `type`, `title`, `status`, `detail` and, for validation failures, a list of field errors.
- Status codes: 400 validation, 401 not authenticated, 403 not allowed, 404 not found, 409 conflict (duplicate slug or stale version), 429 rate limited.

### 7.2 Endpoints

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | /auth/register | Public | Create an account |
| POST | /auth/login | Public | Obtain access and refresh tokens |
| POST | /auth/refresh | Public | Rotate the refresh token |
| POST | /auth/logout | USER | Revoke the refresh token |
| POST | /auth/verify-email | Public | Confirm email with token |
| POST | /auth/forgot-password | Public | Send a reset email |
| POST | /auth/reset-password | Public | Set a new password with token |
| GET | /users/me | USER | Current profile |
| PUT | /users/me | USER | Update profile |
| GET | /users/{username} | Public | Public author profile |
| GET | /admin/users | ADMIN | List users |
| PATCH | /admin/users/{id} | ADMIN | Change role or enabled flag |
| GET | /posts | Public | List published posts (filters: category, tag, author, q) |
| GET | /posts/{slug} | Public | Read one published post |
| GET | /me/posts | AUTHOR | List own posts including drafts |
| POST | /posts | AUTHOR | Create a post |
| PUT | /posts/{id} | Owner or EDITOR | Update a post |
| PATCH | /posts/{id}/status | Owner or EDITOR | Publish, schedule or archive |
| DELETE | /posts/{id} | Owner or EDITOR | Soft delete |
| POST | /posts/{id}/restore | Owner or EDITOR | Restore a deleted post |
| GET | /posts/{id}/revisions | Owner or EDITOR | List revisions |
| GET | /categories | Public | List categories |
| POST, PUT, DELETE | /categories, /categories/{id} | EDITOR | Manage categories |
| GET | /tags | Public | List tags with post counts |
| GET | /posts/{id}/comments | Public | Approved comments for a post |
| POST | /posts/{id}/comments | USER | Add a comment or reply |
| PUT, DELETE | /comments/{id} | Owner (DELETE also EDITOR) | Edit or remove a comment |
| GET | /admin/comments | EDITOR | Moderation queue (filter by status) |
| PATCH | /admin/comments/{id}/status | EDITOR | Approve, reject or mark as spam |
| POST | /media | AUTHOR | Upload an image |
| GET | /media | AUTHOR | List own uploads |
| DELETE | /media/{id} | Owner or EDITOR | Delete an upload |
| GET | /search | Public | Full-text search with pagination |
| GET, PUT | /admin/settings | ADMIN | Read or change site settings |
| GET | /admin/stats | ADMIN | Dashboard totals |

### 7.3 Public web routes (server-rendered)

| Route | Page |
| --- | --- |
| / | Latest posts |
| /posts/{slug} | Single post with comments |
| /category/{slug} | Posts in a category |
| /tag/{slug} | Posts with a tag |
| /author/{username} | Author profile and posts |
| /archive/{year}/{month} | Monthly archive |
| /search?q= | Search results |
| /feed.xml | RSS/Atom feed |
| /sitemap.xml, /robots.txt | Search engine files |

## 8. Security

- **Passwords**: hashed with Argon2id or BCrypt (cost 12) through Spring’s `DelegatingPasswordEncoder`, so the algorithm can be upgraded later.
- **Two filter chains**: `/api/**` is stateless and uses JWT bearer tokens; web pages use a session cookie (`HttpOnly`, `Secure`, `SameSite=Lax`) with CSRF protection enabled.
- **Tokens**: access tokens live 15 minutes and are signed with an asymmetric key (RS256 or EdDSA). Refresh tokens live 7 days, are rotated on every use and are stored only as hashes. Reuse of a rotated token revokes the whole token family.
- **Authorization**: role checks with `@PreAuthorize`, plus ownership checks in the service layer. Never trust an ID from the client without verifying access.
- **Input handling**: Bean Validation on every request DTO; Markdown output is sanitized with an allow-list before storage; Thymeleaf escapes output by default.
- **Uploads**: type verified by content, size limited, files renamed to random keys, never executed or served with a guessed content type.
- **Rate limiting**: login, registration, password reset and comment creation (Bucket4j or at the gateway). Temporary lockout after 5 consecutive failed logins.
- **HTTP headers**: HSTS, Content-Security-Policy, X-Content-Type-Options, Referrer-Policy and frame-ancestors restrictions.
- **Secrets**: supplied through environment variables or a secret manager, never committed to the repository.
- **Supply chain**: Dependabot and OWASP Dependency-Check in CI.
- **Audit**: administrative and moderation actions are recorded in `audit_log`.

## 9. Configuration and Environments

Three Spring profiles are used: `local` (developer machine with Docker Compose), `test` (CI with Testcontainers) and `prod`. Application settings are grouped under the `mii` prefix, for example:

```yaml
mii:
  site:
    name: mii-blog
    posts-per-page: 10
  security:
    jwt:
      access-ttl: 15m
      refresh-ttl: 7d
  media:
    storage: local   # local | s3
    max-size: 5MB
  comments:
    first-comment-moderation: true
```

Environment-specific values (database URL, signing keys, mail credentials, S3 bucket) are injected at deploy time.

## 10. Error Handling, Logging and Monitoring

- A global `@RestControllerAdvice` maps exceptions to Problem Details responses. Domain errors use dedicated exception types (for example `PostNotFoundException`, `SlugAlreadyExistsException`).
- Logs are structured JSON. Each request gets a correlation ID that is returned in a response header and included in every log line. Passwords, tokens and personal data are never logged.
- Spring Boot Actuator exposes `health`, `info`, `metrics` and `prometheus`. Only `health` is public; the rest require ADMIN or network-level restriction.
- Suggested alerts: error rate, p95 latency, database connection pool saturation and failed scheduled jobs.

## 11. Testing Strategy

| Level | Scope | Tools |
| --- | --- | --- |
| Unit | Services, mappers, slug and Markdown utilities | JUnit 5, Mockito |
| Slice | Controllers and repositories in isolation | `@WebMvcTest`, `@DataJpaTest` with a real PostgreSQL container |
| Integration | Full flows such as register, login, write, publish, comment | `@SpringBootTest`, Testcontainers |
| Security | Role and ownership rules for every endpoint | Spring Security Test |
| Contract | API matches the published OpenAPI document | springdoc plus a contract check in CI |
| Performance | Public pages and search under load | Gatling or k6 before each release |

The CI pipeline fails the build when tests fail, coverage drops below the target, or dependency scanning finds a high-severity issue.

## 12. Version Control, Commit Hygiene and Granularity

Every change reaches `main` as a small, single-purpose, reviewed commit that builds and passes its tests on its own. These rules keep history readable, make `git bisect` and reverts safe, and let a reviewer follow each step.

### 12.1 Branching and merging

- `main` is always deployable and protected: no direct pushes, no force pushes, and every change needs at least one approving review and a green CI run.
- Work happens on short-lived branches (target: merged within 3 days) named `<type>/<ticket>-<short-description>`, for example `feat/42-scheduled-publishing`.
- History on `main` is linear. Pull requests are merged with rebase-and-merge so the granular commits survive. Squash-merge is used only when a branch holds a single logical change with noisy intermediate commits.
- Releases are annotated tags `vMAJOR.MINOR.PATCH` on `main`, and the changelog is generated from commit messages.

### 12.2 Commit message format

Commits follow the Conventional Commits format:

```
<type>(<scope>): <summary>

<body: what changed and why>

<footer: Refs #123, BREAKING CHANGE: ...>
```

- **Type**: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore` or `revert`.
- **Scope**: the feature package or area, such as `auth`, `user`, `post`, `taxonomy`, `comment`, `media`, `search`, `feed`, `admin`, `web`, `db` or `deps`.
- **Summary**: imperative mood (add, fix, remove), lower case, no trailing period, at most 72 characters.
- **Body**: wrapped at 72 columns; explains why the change is needed and any trade-off, not a line-by-line description of the diff. Optional for trivial changes, expected for everything else.
- **Footer**: an issue reference (`Refs #42`, `Closes #42`) and a `BREAKING CHANGE:` note for any API or schema change that is not backward compatible.

Example:

```
feat(post): publish scheduled posts automatically

Add a scheduler that moves SCHEDULED posts to PUBLISHED when their
publish_at time has passed. A ShedLock lock prevents duplicate runs
when several instances are running.

Refs #42
```

### 12.3 Granularity rules

| Rule | Detail |
| --- | --- |
| One logical change per commit | The summary can be written without the word and. If it cannot, split the commit. |
| Every commit is green | Each commit compiles and passes the tests, so any commit can be checked out, bisected or reverted alone. |
| Tests travel with code | A change and the tests that cover it are in the same commit. |
| Schema and code together | A Flyway migration is committed with the entity and code that need it, so the application starts at every commit. |
| Keep refactors apart | Refactoring, renaming, formatting, dependency upgrades and behavior changes are separate commits, never mixed. |
| Size guideline | About 300 changed lines or fewer per commit, excluding generated files and migrations; about 600 lines or 10 commits per pull request. Larger work is split into a stack of pull requests. |
| Clean up before review | Work-in-progress commits are folded away with `git commit --fixup` and `git rebase -i --autosquash` before the pull request leaves draft. |

Example: revision history (FR-POST-07) is delivered as four commits, each with its own tests:

1. `feat(db): add post_revisions table and repository`
2. `feat(post): record a revision on every post update`
3. `feat(post): keep only the latest 20 revisions per post`
4. `feat(post): add GET /posts/{id}/revisions endpoint`

### 12.4 Repository hygiene

- Never commit secrets: passwords, tokens, private keys, `.env` files or production configuration. Secret scanning runs in a pre-commit hook and in CI. A leaked secret is rotated immediately; removing it from history is not enough.
- Never commit build output (`target/`, `build/`), IDE settings, logs, local uploads or large binaries. A maintained `.gitignore` covers them.
- Flyway migrations are immutable once merged. A mistake is fixed by a new migration, never by editing an old one.
- No commented-out code, debug output, or `TODO` without a ticket reference.
- Shared history is never rewritten. Force-pushing (with `--force-with-lease`) is allowed only on your own unmerged branch. Mistakes on `main` are undone with `git revert`, using the `revert` type.
- Commits are signed, and the author name and email are real and consistent. No shared accounts.
- `.editorconfig` and `.gitattributes` fix indentation, encoding and line endings, and Spotless applies formatting automatically, so style never creates noise in diffs.

### 12.5 Pull requests

- One concern per pull request, with a description covering what changed, why, how it was tested, and any migration or rollout notes. Link the issue.
- Open a draft early for feedback; mark it ready only when the history is clean and CI is green.
- Reviewers also read the commit list: unclear messages, mixed concerns and broken intermediate commits are valid review comments.
- The first review response is expected within one business day.

### 12.6 Automated enforcement

| Where | Check |
| --- | --- |
| commit-msg hook | Message matches the Conventional Commits format and the 72-character summary limit |
| pre-commit hook | Spotless format check and secret scan |
| CI on every pull request | Lints every commit message in the branch; runs build, tests and dependency scan on the head commit |
| Branch protection on main | Required reviews and status checks, linear history, signed commits, no force pushes |
| Release job | Generates the changelog and version from commit types (feat = minor, fix = patch, breaking change = major) |

Hooks are installed by a tool configured in the repository (for example the pre-commit framework), so a new contributor gets them with one setup command. Before opening a large pull request, authors can confirm that every commit builds by running the build on each one with `git rebase --exec`.

## 13. Deployment and Operations

- **Packaging**: a multi-stage Docker build produces a small runtime image from the executable JAR.
- **Hosting**: v1.0 runs on a single Linux VM with Docker Compose (app, PostgreSQL and a reverse proxy with automatic TLS, such as Caddy). Media stays on local disk until the app runs on more than one instance, then moves to S3-compatible storage.
- **Local development**: Docker Compose starts the app, PostgreSQL and Mailpit with one command.
- **CI/CD**: on every push, build, test, format check, commit message lint, secret scan, vulnerability scan; on merge to the main branch, publish the image and deploy to staging, then to production after approval.
- **Database**: Flyway runs migrations on startup. Migrations must be backward compatible with the previous release so rolling deployments are safe.
- **Backups**: nightly PostgreSQL dumps retained for 14 days; versioning enabled on the media bucket; restore procedure tested at least once before launch.
- **Caching**: Caffeine cache for rendered post pages and category lists, evicted when content changes; ETag and Cache-Control headers for public pages and media.

## 14. Delivery Plan

Indicative plan for a team of two developers.

| Milestone | Scope | Indicative duration |
| --- | --- | --- |
| M1: Foundation | Project skeleton, Docker Compose, Flyway, Git hooks and branch protection, user accounts, authentication, roles | 2 weeks |
| M2: Content | Posts, Markdown pipeline, categories and tags, revisions, slug history, scheduling | 3 weeks |
| M3: Community | Comments, moderation queue, media uploads and storage backends | 2 weeks |
| M4: Discovery | Server-rendered pages, search, RSS, sitemap, SEO metadata | 2 weeks |
| M5: Hardening | Admin dashboard, audit log, security review, load testing, documentation, release | 2 weeks |

## 15. Acceptance Criteria for v1.0

- Every requirement in section 3 is implemented and covered by at least one automated test.
- All endpoints in section 7 are documented in OpenAPI and protected as specified.
- Performance targets in section 4 are met in a load test.
- The security checklist in section 8 is completed and reviewed.
- A clean environment can be brought up from the repository with a single documented command.
- Backup and restore have been demonstrated.

* Every merged change follows the commit and branching rules in section 12, and CI enforces them.

## 16. Risks and Open Questions

### 16.1 Risks

| Risk | Mitigation |
| --- | --- |
| Comment spam | First-comment moderation, rate limits, optional spam-check integration later |
| Stored XSS through Markdown | Allow-list sanitizer, Content-Security-Policy, security tests with malicious payloads |
| PostgreSQL search quality is not enough | Keep search behind an interface so it can move to OpenSearch or Meilisearch |
| Media storage growth | Size limits, thumbnails, S3 lifecycle rules, periodic orphan cleanup |
| Scheduler runs twice on multiple nodes | Use a database lock (for example ShedLock) for scheduled jobs |

### 16.2 Open questions and answers

1. What will the author and admin dashboard be built with: Thymeleaf with htmx, or a separate SPA that consumes the REST API?

   **Answer:** Thymeleaf with htmx. v1.0 stays one deployable JAR with no separate JavaScript build, and the REST API remains available for a future SPA or mobile app.
2. Maven or Gradle as the build tool?

   **Answer:** Maven. Its standard lifecycle and plugins cover every build step in this spec (formatting, migrations, dependency scanning), and a single build tool keeps CI and onboarding simple.
3. Should social login (Google, GitHub) be included in v1.0?

   **Answer:** No. v1.0 supports email and password only, which keeps the security review smaller. Social login through Spring Security’s OAuth2 client is the first candidate after launch.
4. Is multi-language content needed?

   **Answer:** No. v1.0 is single-language. Everything is stored and served as UTF-8, so posts can be written in any language; per-post locales and a translated interface come later if needed.
5. Should guests be allowed to comment (with CAPTCHA), or only registered users?

   **Answer:** Registered users only. Email verification and first-comment moderation (FR-COM-02) already limit spam. Guest comments with CAPTCHA are reconsidered only if participation turns out to be low.
6. Which hosting target is planned (single VM, container platform, or managed cloud)?

   **Answer:** A single Linux VM running Docker Compose (app, PostgreSQL and a reverse proxy with automatic TLS, such as Caddy), with the nightly backups from section 13. Media stays on local disk until the app runs on more than one instance, then moves to S3-compatible storage.
