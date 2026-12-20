# mii-blog

Multi-author blogging platform on Spring Boot. See [the spec](docs/spec/mii-blog-spec.md), [contracts](docs/contracts.md) and [tickets](docs/tickets.md).

Needs JDK 21 or newer; nothing else has to be installed. Before the first commit, run `scripts/setup.sh` to install the git hooks and read [CONTRIBUTING.md](CONTRIBUTING.md).

| Task | Command |
| --- | --- |
| Run with a temporary database | `scripts/dev.sh -- --port 8080` |
| Test | `scripts/test.sh` |
| Check or fix formatting | `scripts/lint.sh`, `scripts/lint.sh --fix` |

## Docker Compose

With Docker installed, one command starts the app, PostgreSQL 17 and Mailpit using the `local` profile:

```sh
docker compose up --build
```

- App: http://localhost:8080
- Mail sent by the app: http://localhost:8025

To change ports or credentials, or to create the first admin, copy `.env.example` to `.env`. `docker compose down` stops everything and keeps the data; `docker compose down -v` deletes the database too.
