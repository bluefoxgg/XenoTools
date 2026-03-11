[![build](https://github.com/BlueFoxHost/xenotools/actions/workflows/build.yml/badge.svg)](https://github.com/BlueFoxHost/xenotools/actions/workflows/build.yml)

---

# XenoTools

An open-source Discord bot developed using Java and JDA. A versatile tool for enhancing community engagement and management.

## Features

- ...

## Installation

1. ...

## Usage

- ...

## Sharding

The bot now supports both single-instance and sharded runtime modes.

Environment variables:

- `SHARDING_ENABLED=true|false`
- `SHARD_TOTAL=<int>` (optional, auto if unset/0)
- `SHARD_MIN_ID=<int>` and `SHARD_MAX_ID=<int>` (optional local range)
- `CLUSTER_ID=<string>` (for runtime heartbeats and ops visibility)

Operational notes:

- `/ownership shard_status` shows local shard health summary.
- `/ownership shard_status_detail shard_id:<id>` shows per-shard details.
- `/ownership shard_reconnect shard_id:<id>` requests a reconnect (runtime-dependent).
- `/ownership counter_worker_pause` and `/ownership counter_worker_resume` control the local counter queue worker.

Background worker safety:

- Counter queue processing is shard-aware and skips non-owned guilds.
- Reminders are DB-claimed before delivery to avoid duplicate sends across workers.
- Runtime heartbeats are persisted to `bot_runtime_workers`.

See [docs/sharding-production-runbook.md](docs/sharding-production-runbook.md) for rollout and rollback steps.

## License

This project is licensed under the MIT License - see the [LICENSE](https://github.com/BlueFoxHost/xenotools/blob/production/LICENSE) file for details.
