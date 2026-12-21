# Tickets

Status: todo, doing, done.

## M1: Foundation

| # | Ticket | Requirements | Branch | Status |
| --- | --- | --- | --- | --- |
| 1 | Project skeleton and shared contracts | 5.2, 5.4, 6.1 | dev | done |
| 2 | Git hooks, CI and contributing guide with branch protection | 12.1 to 12.6, 8 supply chain | build/2-git-hooks-ci | done |
| 3 | Dockerfile and Docker Compose | 13, 9 | build/3-docker-compose | done |
| 4 | Design system and layout | 4 accessibility | feat/4-design-system | done |
| 5 | Registration and email verification | FR-AUTH-01 | feat/5-registration | done |
| 6 | Login, refresh and logout; two filter chains | FR-AUTH-02, FR-AUTH-04, 8 | feat/6-login-tokens | done |
| 7 | Password reset | FR-AUTH-03 | feat/7-password-reset | done |
| 8 | Rate limits and login lockout | 8 rate limiting | feat/8-rate-limits | done |
| 9 | Profile API | FR-AUTH-05 (avatar in M3) | feat/9-profile | done |
| 10 | Admin user management and audit log | FR-AUTH-06, 8 audit | feat/10-admin-users | done |
| 11 | Account web pages | FR-AUTH-01 to 06 | feat/11-account-pages | done |
| 12 | Correlation IDs and JSON logs | 10 | feat/12-request-logging | done |
| 13 | Role rules and full-flow tests | 11 | test/13-auth-flows | done |

## M2: Content

| # | Ticket | Requirements | Branch | Status |
| --- | --- | --- | --- | --- |
| 14 | Markdown pipeline, slugs and reading time | FR-POST-04, parts of 03 and 08, 8 input handling | feat/14-markdown | done |
| 15 | Categories and tags: data and category API | FR-TAX-01, FR-TAX-02 | feat/15-taxonomy | done |
| 16 | Create, edit and list own posts | FR-POST-01, 03, 05 | feat/16-posts | done |
| 17 | Status changes, scheduler, delete and restore | FR-POST-02, 06, 09 | feat/17-lifecycle | done |
| 18 | Public post and tag API | FR-POST-03, 08, FR-TAX-03 | feat/18-public-posts | done |
| 19 | Post revisions | FR-POST-07 | feat/19-revisions | done |
| 20 | M2 role matrix, full flow and API document checks | 11 | test/20-content-flows | done |
