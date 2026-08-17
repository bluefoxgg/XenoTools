[![build](https://github.com/BlueFoxHost/xenotools/actions/workflows/build.yml/badge.svg)](https://github.com/BlueFoxHost/xenotools/actions/workflows/build.yml)

# XenoTools 2

XenoTools is a self-hosted utility and operations toolkit. Discord is an optional adapter, not the application core.

## Architecture

| Module | Responsibility |
| --- | --- |
| `xenotools-core` | Framework-free tool requests, results, policies, and handlers |
| `xenotools-runtime` | SQLite schema, configuration, and v1 counter migration |
| `xenotools-cli` | Picocli terminal interface |
| `xenotools-http` | Authenticated Javalin HTTP interface |
| `xenotools-discord` | JDA adapter and Discord-specific counter system |
| `xenotools-app` | Executable composition and packaging |

The core has no dependency on JDA, HTTP, JDBC, Playwright, or a command-line framework.

## Build

Java 21 or newer is required.

```bash
mvn verify
java -jar xenotools-app/target/xenotools.jar --help
```

## Release verification

Run the same gate used by CI before publishing:

```bash
mvn -B verify
```

The deterministic suite covers:

- core request/result contracts, every local tool, input boundaries, and SSRF target policy;
- CLI parsing, option mapping, exit codes, text output, and JSON output;
- the real HTTP server, health/readiness, bearer authentication, status mapping, malformed JSON, and request IDs;
- configuration defaults, SQLite schema/pragmas/idempotency, and transactional v1 counter migration;
- counter CRUD, goals, queue ordering/deduplication/retry/recovery, and the complete `/counter` registration contract;
- Discord command dispatch, encryption, timestamps, models, and logging utilities;
- the shaded release JAR through CI smoke commands.

JaCoCo HTML reports are written to each module's `target/site/jacoco/index.html`.
Coverage floors are enforced for the new core, runtime, CLI, and HTTP modules. The
legacy Discord module reports coverage without a global floor while its remaining
provider-bound commands are progressively extracted; counter persistence and the
counter command contract are release-gated now.

Tests intentionally do not call Discord, public DNS/WHOIS endpoints, AI providers,
or Playwright browsers. Those boundaries are nondeterministic and require separate
credentialed staging smoke tests.

## CLI

```bash
java -jar xenotools-app/target/xenotools.jar base64 encode "hello"
java -jar xenotools-app/target/xenotools.jar hash --algorithm sha512 "hello"
java -jar xenotools-app/target/xenotools.jar password --length 32 --count 3
java -jar xenotools-app/target/xenotools.jar color "#5865F2"
java -jar xenotools-app/target/xenotools.jar net dns example.com --type MX
java -jar xenotools-app/target/xenotools.jar net ssl example.com
```

Add `--output json` to a tool command for machine-readable output. Local CLI network commands are trusted and may inspect private addresses.

## HTTP server

Set a token and start daemon mode:

```bash
export XENOTOOLS_API_TOKEN="replace-with-a-long-random-value"
java -jar xenotools-app/target/xenotools.jar serve
```

The server binds to `127.0.0.1:8080` by default.

```bash
curl http://127.0.0.1:8080/healthz

curl \
  -H "Authorization: Bearer $XENOTOOLS_API_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"text":"hello"}' \
  http://127.0.0.1:8080/api/v1/tools/base64/encode
```

HTTP network operations block private, loopback, link-local, multicast, and reserved targets, and revalidate redirect destinations.

## Discord adapter and counters

Enable Discord in daemon mode with:

```bash
export XENOTOOLS_DISCORD_ENABLED=true
export DISCORD_TOKEN="..."
export MYSQL_URL="jdbc:mysql://localhost/xenotools"
export MYSQL_USERNAME="..."
export MYSQL_PASSWORD="..."
java -jar xenotools-app/target/xenotools.jar serve
```

The Discord adapter remains isolated in its own module. Its legacy non-counter settings still use MySQL during the v2 transition; counters, goals, and pending counter updates use the v2 SQLite database when launched through `serve`.

The `/counter` command retains:

- all nine counter types;
- voice, text, category, announcement, and stage channels;
- member and boost goals;
- backup/import/clear/list;
- persistent throttled rename jobs with retries and stale-claim recovery;
- join/leave refresh and deleted-channel cleanup;
- `/counter status` and `/counter refresh`.

Counter mutations require Manage Server. Premium gating has been removed and the default guild limit is six (`COUNTER_LIMIT`).

Direct rollback mode remains available with `xenotools discord`; it uses the legacy MySQL counter tables because it does not set the v2 SQLite path.

## Import v1 counters

The importer reads v1 MySQL counter definitions and goals and writes them to SQLite:

```bash
java -jar xenotools-app/target/xenotools.jar migrate-v1-counters \
  --mysql-url "jdbc:mysql://localhost/xenotools" \
  --mysql-user xenotools \
  --mysql-password "..."
```

The import is transactional and idempotent. It never alters MySQL. Pending rename jobs are intentionally not imported; the Discord worker rebuilds them during its first reconciliation.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `XENOTOOLS_DATA_DIR` | OS user data directory | SQLite and runtime data |
| `XENOTOOLS_HTTP_HOST` | `127.0.0.1` | HTTP bind address |
| `XENOTOOLS_HTTP_PORT` | `8080` | HTTP port |
| `XENOTOOLS_API_TOKEN` | required for `serve` | HTTP bearer token |
| `XENOTOOLS_DISCORD_ENABLED` | `false` | Start Discord with the daemon |
| `COUNTER_LIMIT` | `6` | Counters allowed per guild |

Discord provider, AI, screenshot, watch, and counter worker settings remain documented in `example.env`.

## Screenshots

The Discord screenshot command still uses Playwright Chromium:

```bash
mvn exec:java -e \
  -Dexec.mainClass=com.microsoft.playwright.CLI \
  -Dexec.args="install chromium"
```

## License

MIT. See [LICENSE](LICENSE).
