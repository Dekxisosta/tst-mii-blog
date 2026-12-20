# Contributing

The rules come from section 12 of [the spec](docs/spec/mii-blog-spec.md).

## Set up

Run this once per clone:

```sh
scripts/setup.sh
```

It sets `core.hooksPath` to `.githooks` in this repository only. Your global git config is not touched. All worktrees of the clone share the setting.

## Branches

- Branch from the current integration branch and merge within about 3 days.
- Name it `<type>/<ticket>-<short-description>`, for example `feat/42-scheduled-publishing`.
- Never push directly to `main`.

## Commits

```
<type>(<scope>): <summary>

<body: what changed and why, wrapped at 72 columns>

Refs #42
```

| Part | Rule |
| --- | --- |
| type | `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore`, `revert` |
| scope | Optional: `admin`, `api`, `auth`, `comment`, `common`, `db`, `deps`, `feed`, `media`, `post`, `search`, `security`, `taxonomy`, `user`, `web` |
| summary | Imperative mood, starts in lower case, no trailing period, at most 72 characters |
| footer | `Refs #n` or `Closes #n`; `BREAKING CHANGE:` for incompatible API or schema changes |

- One logical change per commit. If the summary needs "and", split it.
- Every commit builds and passes the tests. Tests go in the same commit as the code.
- Keep refactoring, formatting, dependency upgrades and behavior changes apart.
- Aim for about 300 changed lines per commit.
- Use `git revert` with the `revert` type, not the `Revert "..."` message git suggests.
- Sign your commits and use your real name and email.

## Hooks

| Hook | Check |
| --- | --- |
| `commit-msg` | The message rules above |
| `pre-commit` | Secret scan of staged changes; Spotless check when Java or `pom.xml` is staged |

- The secret scan uses [gitleaks](https://github.com/gitleaks/gitleaks) if it is installed, otherwise a small built-in pattern check that catches less. `.env` files are always refused.
- For a false positive, add `gitleaks:allow` in a comment on that line.
- Spotless checks the files as they are on disk, including unstaged changes. Fix findings with `scripts/lint.sh --fix`.
- A secret that was committed must be rotated at once. Removing it from history is not enough.
- Test the hooks with `scripts/test-hooks.sh`.

## Pull requests

- One concern per pull request, at most about 600 changed lines or 10 commits.
- Describe what changed, why, how it was tested, and any migration or rollout notes. Link the issue.
- Open a draft early. Mark it ready when the history is clean and CI is green.
- Fold work-in-progress commits away first: `git commit --fixup <commit>`, then `git rebase -i --autosquash <base>`. CI rejects `fixup!` commits.
- Check that every commit builds: `git rebase --exec "./mvnw -q verify" <base>`.
- Reviewers also read the commit list. A first response is expected within one business day.
- Merge with rebase-and-merge. Squash only when the branch is one logical change.

## CI

| Job | Check |
| --- | --- |
| Commit messages | Hook tests, then every commit message of the branch |
| Build and test | Spotless, tests, at least 80% line coverage of each `*Service` class |
| Secret scan | gitleaks over the history |
| Dependency check | OWASP Dependency-Check, fails on high and critical findings |

Add an [NVD API key](https://nvd.nist.gov/developers/request-an-api-key) as the repository secret `NVD_API_KEY`, or the dependency check is very slow.

## Branch protection for `main`

> **Not active yet.** There is no GitHub repository. Nothing below is enforced until a person with admin rights switches it on.

In **Settings > Branches > Add branch protection rule**, with branch name pattern `main`:

| Setting | Value |
| --- | --- |
| Require a pull request before merging | On |
| Require approvals | 1 |
| Dismiss stale pull request approvals when new commits are pushed | On |
| Require status checks to pass before merging | On |
| Require branches to be up to date before merging | On |
| Required status checks | `Commit messages`, `Build and test`, `Secret scan`, `Dependency check` |
| Require signed commits | On (see below) |
| Require linear history | On |
| Do not allow bypassing the above settings | On |
| Allow force pushes | Off |
| Allow deletions | Off |

In **Settings > General > Pull Requests**: allow rebase merging and squash merging, and turn merge commits off.

The status checks appear in the list only after CI has run once.

**Conflict to decide before switching on:** GitHub cannot sign commits for rebase-and-merge, so it refuses that button on a branch that requires signed commits. The spec asks for both (12.1 and 12.6). Either keep signed commits and merge with squash-and-merge, or keep rebase-and-merge and leave "Require signed commits" off.
